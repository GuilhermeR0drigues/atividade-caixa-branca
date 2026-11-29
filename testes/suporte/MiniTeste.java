package suporte;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Executor de testes mínimo e repetível (sem dependências externas, apenas JDK).
 *
 * <p>Cada caso registra ID, método, caminho(s) do grafo, entrada, pré-condição, resultado
 * ESPERADO (comportamento correto pela especificação) e o resultado OBSERVADO na execução.
 * Situação = PASSOU se observado == esperado, senão FALHOU. Exceções lançadas pelo código
 * em teste viram texto "EXCECAO: Tipo: mensagem" no resultado observado.</p>
 */
public final class MiniTeste {

    /** Um caso de teste executado. */
    public record Caso(String id, String metodo, String caminho, String entrada, String preCondicao,
                       String esperado, String observado, boolean passou) {
    }

    private final String titulo;
    private final List<Caso> casos = new ArrayList<>();

    public MiniTeste(String titulo) {
        this.titulo = titulo;
    }

    public void caso(String id, String metodo, String caminho, String entrada, String preCondicao,
                     String esperado, Callable<String> execucao) {
        System.out.printf("%n>> %s  %s | caminho: %s%n   entrada: %s | pré-condição: %s%n",
                id, metodo, caminho, entrada, preCondicao);
        String observado;
        try {
            observado = execucao.call();
        } catch (Throwable t) {
            observado = descreverExcecao(t);
        }
        boolean passou = esperado.equals(observado);
        casos.add(new Caso(id, metodo, caminho, entrada, preCondicao, esperado, observado, passou));
        System.out.printf("   esperado : %s%n   observado: %s%n   [%s]%n",
                esperado, observado, passou ? "PASSOU" : "FALHOU");
    }

    /** Executa um trecho que deve lançar exceção e descreve a exceção (ou "sem exceção: ..."). */
    public static String capturar(Callable<?> trecho) {
        try {
            Object r = trecho.call();
            return "sem exceção, retornou " + r;
        } catch (Throwable t) {
            return descreverExcecao(t);
        }
    }

    public static String descreverExcecao(Throwable t) {
        StringBuilder sb = new StringBuilder("EXCECAO: ").append(t.getClass().getSimpleName());
        Throwable causa = t.getCause();
        if (causa instanceof java.sql.SQLException sql) {
            sb.append(" (causa SQLException ").append(sql.getSQLState()).append(")");
        }
        return sb.toString();
    }

    public int falhas() {
        return (int) casos.stream().filter(c -> !c.passou()).count();
    }

    /** Imprime o resumo e grava a matriz em Markdown no arquivo indicado. */
    public void finalizar(Path saidaMarkdown) throws IOException {
        int total = casos.size();
        int falhas = falhas();
        System.out.printf("%n%s: %d casos, %d passaram, %d falharam%n", titulo, total, total - falhas, falhas);

        StringBuilder md = new StringBuilder();
        md.append("# ").append(titulo).append("\n\n");
        md.append("| ID | Método | Caminho(s) | Entrada | Pré-condição | Esperado | Observado | Situação |\n");
        md.append("|---|---|---|---|---|---|---|---|\n");
        for (Caso c : casos) {
            md.append("| ").append(c.id()).append(" | ").append(esc(c.metodo())).append(" | ")
              .append(esc(c.caminho())).append(" | ").append(esc(c.entrada())).append(" | ")
              .append(esc(c.preCondicao())).append(" | ").append(esc(c.esperado())).append(" | ")
              .append(esc(c.observado())).append(" | ").append(c.passou() ? "PASSOU" : "FALHOU")
              .append(" |\n");
        }
        md.append("\nTotal: ").append(total).append(" | Passaram: ").append(total - falhas)
          .append(" | Falharam: ").append(falhas).append("\n");
        Files.createDirectories(saidaMarkdown.toAbsolutePath().getParent());
        Files.writeString(saidaMarkdown, md.toString(), StandardCharsets.UTF_8);
    }

    private static String esc(String s) {
        return s.replace("|", "\\|").replace("\n", " ");
    }
}
