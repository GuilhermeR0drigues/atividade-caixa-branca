package br.facens.autenticacao;

/**
 * Falha de infraestrutura (banco inacessível, SQL inválida, tabela inexistente...).
 *
 * <p>CORREÇÃO (E1-05/E1-09): o legado engolia qualquer exceção em {@code catch} vazio e
 * devolvia {@code null} ou {@code false}, tornando "banco fora do ar" indistinguível de
 * "senha errada". Agora a falha é sinalizada com esta exceção, preservando a causa original
 * ({@link #getCause()}) para diagnóstico.</p>
 */
public class FalhaAcessoDadosException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public FalhaAcessoDadosException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
