package br.facens.autenticacao;

import java.util.Map;
import java.util.Objects;

/**
 * Parâmetros de conexão com o banco.
 *
 * <p>CORREÇÃO (E1-03): o legado tinha URL, usuário {@code root} e senha {@code 123} fixos no
 * código-fonte. Aqui os valores vêm de variáveis de ambiente ({@code DB_URL}, {@code DB_USER},
 * {@code DB_PASSWORD}) ou são passados explicitamente, e a senha nunca aparece em
 * {@link #toString()} nem em mensagens de erro.</p>
 */
public final class ConfiguracaoBanco {

    public static final String VAR_URL = "DB_URL";
    public static final String VAR_USUARIO = "DB_USER";
    public static final String VAR_SENHA = "DB_PASSWORD";

    private final String url;
    private final String usuario;
    private final String senha;

    public ConfiguracaoBanco(String url, String usuario, String senha) {
        this.url = exigir(url, VAR_URL);
        this.usuario = exigir(usuario, VAR_USUARIO);
        this.senha = Objects.requireNonNull(senha, VAR_SENHA + " não pode ser nulo");
    }

    /** Lê a configuração das variáveis de ambiente do processo. */
    public static ConfiguracaoBanco doAmbiente() {
        return doMapa(System.getenv());
    }

    /** Variante testável de {@link #doAmbiente()} (permite injetar o ambiente). */
    public static ConfiguracaoBanco doMapa(Map<String, String> ambiente) {
        String url = ambiente.get(VAR_URL);
        String usuario = ambiente.get(VAR_USUARIO);
        String senha = ambiente.get(VAR_SENHA);
        if (url == null || url.isBlank() || usuario == null || usuario.isBlank() || senha == null) {
            throw new IllegalStateException("Configuração de banco incompleta: defina "
                    + VAR_URL + ", " + VAR_USUARIO + " e " + VAR_SENHA);
        }
        return new ConfiguracaoBanco(url, usuario, senha);
    }

    public String getUrl() {
        return url;
    }

    public String getUsuario() {
        return usuario;
    }

    String getSenha() {
        return senha;
    }

    @Override
    public String toString() {
        return "ConfiguracaoBanco[url=" + url + ", usuario=" + usuario + ", senha=***]";
    }

    private static String exigir(String valor, String nome) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(nome + " não pode ser vazio");
        }
        return valor;
    }
}
