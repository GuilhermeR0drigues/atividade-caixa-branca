import fakejdbc.BancoFalso;
import java.nio.file.Path;
import java.sql.Connection;
import suporte.MiniTeste;

/**
 * Testes de caixa branca do código ORIGINAL (original/AutenticacaoLegada.java, sem alterações).
 *
 * <p>O "esperado" é o comportamento CORRETO segundo a especificação de um autenticador seguro.
 * Casos marcados FALHOU são falhas do legado demonstradas por teste (item 3.7 do enunciado).</p>
 *
 * <p>Caminhos: abrirConexao A1 = 1-2-4-5, A2 = 1-2-3-4-5.
 * autenticar C1 = 1-2-3-4-7-8, C2 = 1-2-3-4-5-7-8, C3 = 1-2-6-7-8, C4 = 1-2-3-6-7-8.</p>
 */
public class TestesOriginal {

    private static void prepararBanco() {
        BancoFalso.reiniciar();
        // Esquema legado: senha em texto puro (coluna senha). Dados fictícios.
        BancoFalso.inserirUsuario("ana", "Ana Souza", "Segredo@2026", null);
        BancoFalso.inserirUsuario("admin", "Administrador", "Adm#2026!", null);
        BancoFalso.inserirUsuario("o'brien", "Patrick O'Brien", "Trevo#7", null);
    }

    private static String login(AutenticacaoLegada a, String u, String s) {
        boolean r = a.autenticar(u, s);
        return r + " | '" + a.getUltimoUsuario() + "'";
    }

    public static void main(String[] args) throws Exception {
        MiniTeste t = new MiniTeste("Testes do código ORIGINAL (AutenticacaoLegada)");

        t.caso("CT-O01", "abrirConexao", "A1", "-", "banco disponível",
                "conexão não nula", () -> {
                    prepararBanco();
                    Connection c = new AutenticacaoLegada().abrirConexao();
                    return c != null ? "conexão não nula" : "null";
                });

        t.caso("CT-O02", "abrirConexao", "A2", "-", "banco indisponível (SQLException 08S01)",
                "falha sinalizada por exceção", () -> {
                    prepararBanco();
                    BancoFalso.setDisponivel(false);
                    Connection c = new AutenticacaoLegada().abrirConexao();
                    return c == null ? "retornou null sem sinalizar erro" : "conexão não nula";
                });

        t.caso("CT-O03", "autenticar", "A1 + C2", "ana / Segredo@2026", "usuário ana cadastrado",
                "true | 'Ana Souza'", () -> {
                    prepararBanco();
                    return login(new AutenticacaoLegada(), "ana", "Segredo@2026");
                });

        t.caso("CT-O04", "autenticar", "A1 + C1", "ana / senhaErrada", "instância nova",
                "false | ''", () -> {
                    prepararBanco();
                    return login(new AutenticacaoLegada(), "ana", "senhaErrada");
                });

        t.caso("CT-O05", "autenticar", "A1 + C1", "fantasma / qualquer", "usuário inexistente",
                "false | ''", () -> {
                    prepararBanco();
                    return login(new AutenticacaoLegada(), "fantasma", "qualquer");
                });

        t.caso("CT-O06", "autenticar", "A2 + C3", "ana / Segredo@2026", "banco indisponível",
                "falha sinalizada por exceção", () -> {
                    prepararBanco();
                    BancoFalso.setDisponivel(false);
                    String r = login(new AutenticacaoLegada(), "ana", "Segredo@2026");
                    System.out.println("   erro do banco (engolido): " + BancoFalso.ultimoErro()
                            + " | consultas executadas: " + BancoFalso.sqlExecutadas().size()
                            + " (conexão null -> NPE em createStatement, capturada)");
                    return r;
                });

        t.caso("CT-O07", "autenticar", "A1 + C4", "o'brien / Trevo#7", "usuário legítimo com apóstrofo",
                "true | 'Patrick O'Brien'", () -> {
                    prepararBanco();
                    String r = login(new AutenticacaoLegada(), "o'brien", "Trevo#7");
                    System.out.println("   SQL gerada: " + BancoFalso.ultimaSql());
                    System.out.println("   erro do banco (engolido no catch): " + BancoFalso.ultimoErro());
                    return r;
                });

        t.caso("CT-O08", "autenticar", "A1 + C2 (injeção)", "' OR '1'='1 / ' OR '1'='1",
                "sem credenciais válidas", "false | ''", () -> {
                    prepararBanco();
                    String r = login(new AutenticacaoLegada(), "' OR '1'='1", "' OR '1'='1");
                    System.out.println("   SQL gerada: " + BancoFalso.ultimaSql());
                    return r;
                });

        t.caso("CT-O09", "autenticar", "A1 + C2 (injeção)", "admin' -- / qualquer",
                "sem conhecer a senha do admin", "false | ''", () -> {
                    prepararBanco();
                    String r = login(new AutenticacaoLegada(), "admin' -- ", "qualquer");
                    System.out.println("   SQL gerada: " + BancoFalso.ultimaSql());
                    return r;
                });

        t.caso("CT-O10", "autenticar", "C2 depois C1 (mesma instância)",
                "1) ana / Segredo@2026  2) ana / senhaErrada", "mesma instância reutilizada",
                "2ª chamada: false", () -> {
                    prepararBanco();
                    AutenticacaoLegada a = new AutenticacaoLegada();
                    a.autenticar("ana", "Segredo@2026");
                    return "2ª chamada: " + a.autenticar("ana", "senhaErrada");
                });

        t.caso("CT-O11", "autenticar", "C2 depois A2 + C3 (mesma instância)",
                "1) ana / Segredo@2026  2) ana / Segredo@2026", "banco cai entre as chamadas",
                "2ª chamada: falha sinalizada por exceção", () -> {
                    prepararBanco();
                    AutenticacaoLegada a = new AutenticacaoLegada();
                    a.autenticar("ana", "Segredo@2026");
                    BancoFalso.setDisponivel(false);
                    return "2ª chamada: " + a.autenticar("ana", "Segredo@2026");
                });

        t.caso("CT-O12", "autenticar + getUltimoUsuario", "C2 depois C1 (mesma instância)",
                "1) ana / Segredo@2026  2) fantasma / x", "mesma instância reutilizada",
                "getUltimoUsuario = ''", () -> {
                    prepararBanco();
                    AutenticacaoLegada a = new AutenticacaoLegada();
                    a.autenticar("ana", "Segredo@2026");
                    a.autenticar("fantasma", "x");
                    return "getUltimoUsuario = '" + a.getUltimoUsuario() + "'";
                });

        t.caso("CT-O13", "autenticar", "C2, C1, C1", "3 chamadas (válida, senha errada, inexistente)",
                "contadores do banco falso zerados",
                "abertos: conexões=0 comandos=0 resultados=0", () -> {
                    prepararBanco();
                    AutenticacaoLegada a = new AutenticacaoLegada();
                    a.autenticar("ana", "Segredo@2026");
                    a.autenticar("ana", "senhaErrada");
                    a.autenticar("fantasma", "x");
                    return "abertos: conexões=" + BancoFalso.conexoesNaoFechadas()
                            + " comandos=" + BancoFalso.comandosNaoFechados()
                            + " resultados=" + BancoFalso.resultadosNaoFechados();
                });

        t.caso("CT-O14", "autenticar", "A1 + C1", "null / null", "entrada inválida",
                "entrada rejeitada (IllegalArgumentException)", () -> {
                    prepararBanco();
                    String r = MiniTeste.capturar(() -> new AutenticacaoLegada().autenticar(null, null));
                    System.out.println("   SQL gerada: " + BancoFalso.ultimaSql());
                    return r.startsWith("EXCECAO: IllegalArgumentException")
                            ? "entrada rejeitada (IllegalArgumentException)" : r;
                });

        t.caso("CT-O15", "autenticar", "A1 + C1", "\"\" / \"\" (vazios)", "limite: strings vazias",
                "false | ''", () -> {
                    prepararBanco();
                    return login(new AutenticacaoLegada(), "", "");
                });

        t.caso("CT-O16", "autenticar", "A1 + C4", "ana / Segredo@2026", "tabela usuarios inexistente (42S02)",
                "falha sinalizada por exceção", () -> {
                    prepararBanco();
                    BancoFalso.setTabelaExiste(false);
                    String r = login(new AutenticacaoLegada(), "ana", "Segredo@2026");
                    System.out.println("   erro do banco (engolido no catch): " + BancoFalso.ultimoErro());
                    return r;
                });

        t.caso("CT-O17", "abrirConexao", "A1", "-", "inspeção da URL recebida pelo driver",
                "URL sem credenciais fixas", () -> {
                    prepararBanco();
                    new AutenticacaoLegada().abrirConexao();
                    String url = BancoFalso.ultimaUrl();
                    return url.contains("password=") ? "URL com credenciais fixas: " + url
                            : "URL sem credenciais fixas";
                });

        t.finalizar(Path.of(args.length > 0 ? args[0] : "resultado_original.md"));
        // Saída 0 mesmo com falhas: as falhas do legado são o resultado esperado da demonstração.
    }
}
