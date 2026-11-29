package fakejdbc;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Interpretador mínimo de SQL para os testes. Suporta apenas:
 *
 * <pre>SELECT col[, col...] FROM usuarios WHERE expr</pre>
 *
 * onde {@code expr} combina comparações {@code a = b} com AND/OR (AND tem precedência,
 * como no SQL) e parênteses. Operandos podem ser colunas, literais entre aspas simples
 * ({@code ''} escapa aspas) ou parâmetros {@code ?} (PreparedStatement). Comentários
 * {@code --} e {@code #} encerram a instrução, como no MySQL. Literais não terminados
 * geram erro de sintaxe (SQLState 42000).
 *
 * <p>Parâmetros {@code ?} são tratados como VALORES, nunca reinterpretados como SQL —
 * é exatamente essa a diferença entre Statement concatenado e PreparedStatement.</p>
 */
final class MiniSql {

    private enum Tipo { IDENT, TEXTO, PARAM, IGUAL, VIRGULA, ABRE, FECHA, ASTERISCO, FIM }

    private record Token(Tipo tipo, String valor) {
    }

    private interface Expr {
        boolean avaliar(Map<String, String> linha, List<String> params) throws SQLException;
    }

    private interface Operando {
        String valor(Map<String, String> linha, List<String> params) throws SQLException;
    }

    /** Resultado de uma consulta: colunas projetadas e linhas encontradas. */
    record Resultado(List<String> colunas, List<Map<String, String>> linhas) {
    }

    private final List<Token> tokens;
    private int pos;

    private MiniSql(List<Token> tokens) {
        this.tokens = tokens;
    }

    static Resultado executar(String sql, List<String> params) throws SQLException {
        MiniSql parser = new MiniSql(tokenizar(sql));
        return parser.consulta(params);
    }

    // ------------------------------------------------------------------ léxico

    private static List<Token> tokenizar(String sql) throws SQLException {
        List<Token> lista = new ArrayList<>();
        int i = 0;
        while (i < sql.length()) {
            char c = sql.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-') {
                break; // comentário até o fim
            } else if (c == '#') {
                break;
            } else if (c == '\'') {
                StringBuilder sb = new StringBuilder();
                i++;
                boolean fechado = false;
                while (i < sql.length()) {
                    char d = sql.charAt(i);
                    if (d == '\'') {
                        if (i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                            sb.append('\'');
                            i += 2;
                            continue;
                        }
                        fechado = true;
                        i++;
                        break;
                    }
                    sb.append(d);
                    i++;
                }
                if (!fechado) {
                    throw erroSintaxe("literal de texto não terminado");
                }
                lista.add(new Token(Tipo.TEXTO, sb.toString()));
            } else if (Character.isLetterOrDigit(c) || c == '_') {
                int ini = i;
                while (i < sql.length()
                        && (Character.isLetterOrDigit(sql.charAt(i)) || sql.charAt(i) == '_')) {
                    i++;
                }
                lista.add(new Token(Tipo.IDENT, sql.substring(ini, i)));
            } else if (c == '=') {
                lista.add(new Token(Tipo.IGUAL, "="));
                i++;
            } else if (c == ',') {
                lista.add(new Token(Tipo.VIRGULA, ","));
                i++;
            } else if (c == '(') {
                lista.add(new Token(Tipo.ABRE, "("));
                i++;
            } else if (c == ')') {
                lista.add(new Token(Tipo.FECHA, ")"));
                i++;
            } else if (c == '*') {
                lista.add(new Token(Tipo.ASTERISCO, "*"));
                i++;
            } else if (c == '?') {
                lista.add(new Token(Tipo.PARAM, "?"));
                i++;
            } else {
                throw erroSintaxe("caractere inesperado '" + c + "'");
            }
        }
        lista.add(new Token(Tipo.FIM, ""));
        return lista;
    }

    // ---------------------------------------------------------------- sintaxe

    private Resultado consulta(List<String> params) throws SQLException {
        palavra("SELECT");
        List<String> colunas = new ArrayList<>();
        do {
            if (atual().tipo == Tipo.ASTERISCO) {
                pos++;
                colunas.add("*");
            } else {
                colunas.add(ident());
            }
        } while (aceitar(Tipo.VIRGULA));
        palavra("FROM");
        String tabela = ident();
        if (!"usuarios".equalsIgnoreCase(tabela) || !BancoFalso.tabelaExiste) {
            throw new SQLException("Table 'loja." + tabela + "' doesn't exist", "42S02", 1146);
        }
        palavra("WHERE");
        int[] contador = {0};
        Expr where = ou(contador);
        if (atual().tipo != Tipo.FIM) {
            throw erroSintaxe("trecho inesperado próximo de '" + atual().valor + "'");
        }
        if (contador[0] != params.size()) {
            throw new SQLException("Quantidade de parâmetros inválida", "07001");
        }

        List<String> colunasFinais = new ArrayList<>();
        for (String col : colunas) {
            if ("*".equals(col)) {
                colunasFinais.addAll(List.of("usuario", "nome", "senha", "senha_hash"));
            } else {
                colunasFinais.add(col.toLowerCase());
            }
        }
        List<Map<String, String>> encontradas = new ArrayList<>();
        for (Map<String, String> linha : BancoFalso.linhas()) {
            if (where.avaliar(linha, params)) {
                Map<String, String> projetada = new LinkedHashMap<>();
                for (String col : colunasFinais) {
                    if (!linha.containsKey(col)) {
                        throw new SQLException("Unknown column '" + col + "'", "42S22", 1054);
                    }
                    projetada.put(col, linha.get(col));
                }
                encontradas.add(projetada);
            }
        }
        return new Resultado(colunasFinais, encontradas);
    }

    private Expr ou(int[] contador) throws SQLException {
        Expr esq = e(contador);
        while (palavraOpcional("OR")) {
            Expr a = esq;
            Expr b = e(contador);
            esq = (l, p) -> a.avaliar(l, p) || b.avaliar(l, p);
        }
        return esq;
    }

    private Expr e(int[] contador) throws SQLException {
        Expr esq = comparacao(contador);
        while (palavraOpcional("AND")) {
            Expr a = esq;
            Expr b = comparacao(contador);
            esq = (l, p) -> a.avaliar(l, p) && b.avaliar(l, p);
        }
        return esq;
    }

    private Expr comparacao(int[] contador) throws SQLException {
        if (aceitar(Tipo.ABRE)) {
            Expr interna = ou(contador);
            esperar(Tipo.FECHA);
            return interna;
        }
        Operando a = operando(contador);
        esperar(Tipo.IGUAL);
        Operando b = operando(contador);
        return (l, p) -> {
            String va = a.valor(l, p);
            String vb = b.valor(l, p);
            return va != null && va.equals(vb); // NULL = x é desconhecido (falso)
        };
    }

    private Operando operando(int[] contador) throws SQLException {
        Token t = atual();
        pos++;
        switch (t.tipo) {
            case TEXTO:
                return (l, p) -> t.valor;
            case PARAM:
                int indice = contador[0]++;
                return (l, p) -> p.get(indice);
            case IDENT:
                String col = t.valor.toLowerCase();
                return (l, p) -> {
                    if (!l.containsKey(col)) {
                        throw new SQLException("Unknown column '" + col + "'", "42S22", 1054);
                    }
                    return l.get(col);
                };
            default:
                throw erroSintaxe("operando esperado próximo de '" + t.valor + "'");
        }
    }

    // ------------------------------------------------------------- auxiliares

    private Token atual() {
        return tokens.get(pos);
    }

    private boolean aceitar(Tipo tipo) {
        if (atual().tipo == tipo) {
            pos++;
            return true;
        }
        return false;
    }

    private void esperar(Tipo tipo) throws SQLException {
        if (!aceitar(tipo)) {
            throw erroSintaxe("esperado " + tipo + " próximo de '" + atual().valor + "'");
        }
    }

    private String ident() throws SQLException {
        Token t = atual();
        if (t.tipo != Tipo.IDENT) {
            throw erroSintaxe("identificador esperado próximo de '" + t.valor + "'");
        }
        pos++;
        return t.valor;
    }

    private void palavra(String p) throws SQLException {
        if (!palavraOpcional(p)) {
            throw erroSintaxe(p + " esperado próximo de '" + atual().valor + "'");
        }
    }

    private boolean palavraOpcional(String p) {
        Token t = atual();
        if (t.tipo == Tipo.IDENT && t.valor.equalsIgnoreCase(p)) {
            pos++;
            return true;
        }
        return false;
    }

    private static SQLException erroSintaxe(String detalhe) {
        return new SQLException("You have an error in your SQL syntax: " + detalhe, "42000", 1064);
    }
}
