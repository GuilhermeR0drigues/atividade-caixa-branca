import br.facens.autenticacao.AutenticacaoRevisada;
import br.facens.autenticacao.ConfiguracaoBanco;
import br.facens.autenticacao.HashSenha;
import fakejdbc.BancoFalso;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.Map;
import suporte.MiniTeste;

/**
 * Testes da versão REVISADA. Usa o mesmo banco falso dos testes do original, agora no esquema
 * migrado (coluna senha_hash com PBKDF2). Todos os casos devem PASSAR; o processo termina com
 * código 1 se algum falhar.
 */
public class TestesRevisado {

    private static final ConfiguracaoBanco CONFIG =
            new ConfiguracaoBanco("jdbc:fake:loja", "app_login", "senha-de-teste");

    private static void prepararBanco() {
        BancoFalso.reiniciar();
        BancoFalso.inserirUsuario("ana", "Ana Souza", null, HashSenha.gerar("Segredo@2026"));
        BancoFalso.inserirUsuario("admin", "Administrador", null, HashSenha.gerar("Adm#2026!"));
        BancoFalso.inserirUsuario("o'brien", "Patrick O'Brien", null, HashSenha.gerar("Trevo#7"));
    }

    private static AutenticacaoRevisada nova() {
        return new AutenticacaoRevisada(CONFIG);
    }

    private static String login(AutenticacaoRevisada a, String u, String s) {
        boolean r = a.autenticar(u, s);
        return r + " | '" + a.getUltimoUsuario() + "'";
    }

    private static String abertos() {
        return "abertos: conexões=" + BancoFalso.conexoesNaoFechadas()
                + " comandos=" + BancoFalso.comandosNaoFechados()
                + " resultados=" + BancoFalso.resultadosNaoFechados();
    }

    public static void main(String[] args) throws Exception {
        MiniTeste t = new MiniTeste("Testes da versão REVISADA (AutenticacaoRevisada)");

        t.caso("CT-R01", "abrirConexao", "conexão ok", "-", "banco disponível",
                "conexão não nula", () -> {
                    prepararBanco();
                    try (Connection c = nova().abrirConexao()) {
                        return c != null ? "conexão não nula" : "null";
                    }
                });

        t.caso("CT-R02", "abrirConexao", "falha de conexão", "-", "banco indisponível",
                "EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01)", () -> {
                    prepararBanco();
                    BancoFalso.setDisponivel(false);
                    return MiniTeste.capturar(() -> nova().abrirConexao());
                });

        t.caso("CT-R03", "autenticar", "válido", "ana / Segredo@2026", "usuário ana cadastrado",
                "true | 'Ana Souza'", () -> {
                    prepararBanco();
                    return login(nova(), "ana", "Segredo@2026");
                });

        t.caso("CT-R04", "autenticar", "senha errada", "ana / senhaErrada", "instância nova",
                "false | ''", () -> {
                    prepararBanco();
                    return login(nova(), "ana", "senhaErrada");
                });

        t.caso("CT-R05", "autenticar", "usuário inexistente", "fantasma / qualquer", "-",
                "false | ''", () -> {
                    prepararBanco();
                    return login(nova(), "fantasma", "qualquer");
                });

        t.caso("CT-R06", "autenticar", "falha de conexão", "ana / Segredo@2026", "banco indisponível",
                "EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01)", () -> {
                    prepararBanco();
                    BancoFalso.setDisponivel(false);
                    return MiniTeste.capturar(() -> nova().autenticar("ana", "Segredo@2026"));
                });

        t.caso("CT-R07", "autenticar", "válido", "o'brien / Trevo#7", "usuário legítimo com apóstrofo",
                "true | 'Patrick O'Brien'", () -> {
                    prepararBanco();
                    return login(nova(), "o'brien", "Trevo#7");
                });

        t.caso("CT-R08", "autenticar", "usuário inexistente (injeção)", "' OR '1'='1 / ' OR '1'='1", "-",
                "false | ''", () -> {
                    prepararBanco();
                    String r = login(nova(), "' OR '1'='1", "' OR '1'='1");
                    System.out.println("   SQL executada: " + BancoFalso.ultimaSql());
                    return r;
                });

        t.caso("CT-R09", "autenticar", "usuário inexistente (injeção)", "admin' -- / qualquer", "-",
                "false | ''", () -> {
                    prepararBanco();
                    String r = login(nova(), "admin' -- ", "qualquer");
                    System.out.println("   SQL executada: " + BancoFalso.ultimaSql());
                    return r;
                });

        t.caso("CT-R10", "autenticar", "válido depois senha errada",
                "1) ana / Segredo@2026  2) ana / senhaErrada", "mesma instância reutilizada",
                "2ª chamada: false | ''", () -> {
                    prepararBanco();
                    AutenticacaoRevisada a = nova();
                    a.autenticar("ana", "Segredo@2026");
                    return "2ª chamada: " + login(a, "ana", "senhaErrada");
                });

        t.caso("CT-R11", "autenticar", "válido depois falha de conexão",
                "1) ana / Segredo@2026  2) ana / Segredo@2026", "banco cai entre as chamadas",
                "2ª chamada: EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01) | ''", () -> {
                    prepararBanco();
                    AutenticacaoRevisada a = nova();
                    a.autenticar("ana", "Segredo@2026");
                    BancoFalso.setDisponivel(false);
                    String r = MiniTeste.capturar(() -> a.autenticar("ana", "Segredo@2026"));
                    return "2ª chamada: " + r + " | '" + a.getUltimoUsuario() + "'";
                });

        t.caso("CT-R12", "autenticar", "válido, senha errada, inexistente",
                "3 chamadas", "contadores zerados",
                "abertos: conexões=0 comandos=0 resultados=0", () -> {
                    prepararBanco();
                    AutenticacaoRevisada a = nova();
                    a.autenticar("ana", "Segredo@2026");
                    a.autenticar("ana", "senhaErrada");
                    a.autenticar("fantasma", "x");
                    return abertos();
                });

        t.caso("CT-R13", "autenticar", "validação (nulo)", "null / null", "-",
                "EXCECAO: IllegalArgumentException", () -> {
                    prepararBanco();
                    return MiniTeste.capturar(() -> nova().autenticar(null, null));
                });

        t.caso("CT-R14", "autenticar", "validação (vazio)", "\"\" / \"\"", "limite: strings vazias",
                "false | '' | consultas=0", () -> {
                    prepararBanco();
                    String r = login(nova(), "", "");
                    return r + " | consultas=" + BancoFalso.sqlExecutadas().size();
                });

        t.caso("CT-R15", "autenticar", "validação (limite de tamanho)",
                "usuário com 128 e com 129 caracteres", "limite: TAMANHO_MAXIMO=128",
                "128: false (consultou) | 129: false (não consultou)", () -> {
                    prepararBanco();
                    AutenticacaoRevisada a = nova();
                    boolean r128 = a.autenticar("u".repeat(128), "x");
                    int q128 = BancoFalso.sqlExecutadas().size();
                    boolean r129 = a.autenticar("u".repeat(129), "x");
                    int q129 = BancoFalso.sqlExecutadas().size() - q128;
                    return "128: " + r128 + (q128 == 1 ? " (consultou)" : " (não consultou)")
                            + " | 129: " + r129 + (q129 == 1 ? " (consultou)" : " (não consultou)");
                });

        t.caso("CT-R16", "autenticar", "falha na consulta", "ana / Segredo@2026",
                "tabela usuarios inexistente (42S02)",
                "EXCECAO: FalhaAcessoDadosException (causa SQLException 42S02)", () -> {
                    prepararBanco();
                    BancoFalso.setTabelaExiste(false);
                    return MiniTeste.capturar(() -> nova().autenticar("ana", "Segredo@2026"));
                });

        t.caso("CT-R17", "autenticar", "falha na consulta", "ana / Segredo@2026",
                "tabela inexistente; verificar recursos após a exceção",
                "abertos: conexões=0 comandos=0 resultados=0", () -> {
                    prepararBanco();
                    BancoFalso.setTabelaExiste(false);
                    MiniTeste.capturar(() -> nova().autenticar("ana", "Segredo@2026"));
                    return abertos();
                });

        t.caso("CT-R18", "autenticar", "registro duplicado", "ana / Segredo@2026",
                "dois registros com usuario=ana",
                "EXCECAO: FalhaAcessoDadosException", () -> {
                    prepararBanco();
                    BancoFalso.inserirUsuario("ana", "Outra Ana", null, HashSenha.gerar("Segredo@2026"));
                    return MiniTeste.capturar(() -> nova().autenticar("ana", "Segredo@2026"));
                });

        t.caso("CT-R19", "abrirConexao", "fonte devolve null", "-", "FonteConexao retorna null",
                "EXCECAO: FalhaAcessoDadosException", () -> {
                    prepararBanco();
                    return MiniTeste.capturar(() -> new AutenticacaoRevisada(() -> null).abrirConexao());
                });

        t.caso("CT-R20", "ConfiguracaoBanco", "config ausente", "ambiente sem DB_URL/DB_USER/DB_PASSWORD",
                "-", "EXCECAO: IllegalStateException", () ->
                        MiniTeste.capturar(() -> ConfiguracaoBanco.doMapa(Map.of())));

        t.caso("CT-R21", "ConfiguracaoBanco", "toString", "senha-de-teste", "-",
                "senha mascarada", () ->
                        CONFIG.toString().contains("senha-de-teste") ? "senha exposta: " + CONFIG
                                : "senha mascarada");

        t.caso("CT-R22", "autenticar", "inspeção da SQL", "' OR '1'='1 / x", "-",
                "SQL parametrizada, sem a entrada concatenada", () -> {
                    prepararBanco();
                    nova().autenticar("' OR '1'='1", "x");
                    String sql = BancoFalso.ultimaSql();
                    String comando = sql.substring(0, sql.indexOf("  -- parâmetros="));
                    return comando.contains("?") && !comando.contains("OR '1'")
                            ? "SQL parametrizada, sem a entrada concatenada" : "SQL concatenada: " + sql;
                });

        t.caso("CT-R23", "HashSenha.verificar", "hash inválido", "senha qualquer / hash 'abc' e null", "-",
                "false | false", () ->
                        HashSenha.verificar("x", "abc") + " | " + HashSenha.verificar("x", null));

        t.finalizar(Path.of(args.length > 0 ? args[0] : "resultado_revisado.md"));
        if (t.falhas() > 0) {
            System.exit(1);
        }
    }
}
