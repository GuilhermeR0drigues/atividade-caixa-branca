package fakejdbc;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Banco de dados em memória usado SOMENTE nos testes (test double do MySQL).
 *
 * <p>Ele é exposto por um driver JDBC falso ({@link DriverFalso}) que aceita as URLs
 * {@code jdbc:mysql:...} (a mesma URL fixa do código legado) e {@code jdbc:fake:...}.
 * Assim o código ORIGINAL roda sem nenhuma alteração e as consultas SQL concatenadas são
 * de fato interpretadas por {@link MiniSql}, permitindo reproduzir injeção de SQL,
 * erros de sintaxe e falhas de conexão de forma determinística.</p>
 *
 * <p>Também contabiliza conexões, comandos e result sets abertos/fechados para
 * evidenciar vazamento de recursos.</p>
 */
public final class BancoFalso {

    private static final List<Map<String, String>> USUARIOS = new ArrayList<>();
    private static final List<String> SQL_EXECUTADAS = new ArrayList<>();

    static String ultimaUrl;
    static String ultimoErro;
    static boolean disponivel = true;
    static boolean tabelaExiste = true;

    static int conexoesAbertas;
    static int conexoesFechadas;
    static int comandosAbertos;
    static int comandosFechados;
    static int resultadosAbertos;
    static int resultadosFechados;

    private static boolean registrado;

    private BancoFalso() {
    }

    /** Registra o driver (uma vez) e restaura o estado padrão, sem usuários. */
    public static synchronized void reiniciar() {
        if (!registrado) {
            try {
                DriverManager.registerDriver(new DriverFalso());
            } catch (SQLException e) {
                throw new IllegalStateException("Não foi possível registrar o driver falso", e);
            }
            registrado = true;
        }
        USUARIOS.clear();
        SQL_EXECUTADAS.clear();
        ultimaUrl = null;
        ultimoErro = null;
        disponivel = true;
        tabelaExiste = true;
        conexoesAbertas = conexoesFechadas = 0;
        comandosAbertos = comandosFechados = 0;
        resultadosAbertos = resultadosFechados = 0;
    }

    /**
     * Insere um usuário. A coluna {@code senha} (texto puro) representa o esquema legado;
     * {@code senha_hash} representa o esquema migrado usado pela versão revisada.
     */
    public static void inserirUsuario(String usuario, String nome, String senha, String senhaHash) {
        Map<String, String> linha = new LinkedHashMap<>();
        linha.put("usuario", usuario);
        linha.put("nome", nome);
        linha.put("senha", senha);
        linha.put("senha_hash", senhaHash);
        USUARIOS.add(linha);
    }

    public static void setDisponivel(boolean valor) {
        disponivel = valor;
    }

    public static void setTabelaExiste(boolean valor) {
        tabelaExiste = valor;
    }

    public static int conexoesNaoFechadas() {
        return conexoesAbertas - conexoesFechadas;
    }

    public static int comandosNaoFechados() {
        return comandosAbertos - comandosFechados;
    }

    public static int resultadosNaoFechados() {
        return resultadosAbertos - resultadosFechados;
    }

    public static List<String> sqlExecutadas() {
        return Collections.unmodifiableList(SQL_EXECUTADAS);
    }

    /** URL recebida na última tentativa de conexão (para inspecionar credenciais fixas). */
    public static String ultimaUrl() {
        return ultimaUrl;
    }

    /** Último erro SQL lançado pelo banco falso (SQLState + mensagem), ou null. */
    public static String ultimoErro() {
        return ultimoErro;
    }

    public static String ultimaSql() {
        return SQL_EXECUTADAS.isEmpty() ? null : SQL_EXECUTADAS.get(SQL_EXECUTADAS.size() - 1);
    }

    static void registrarSql(String sql) {
        SQL_EXECUTADAS.add(sql);
    }

    static List<Map<String, String>> linhas() {
        return USUARIOS;
    }
}
