package br.facens.autenticacao;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Hash de senhas com PBKDF2-HMAC-SHA256 + salt aleatório (somente JDK, sem dependências).
 *
 * <p>CORREÇÃO (E1-04): o legado comparava a senha em texto puro dentro da SQL
 * ({@code senha = '...'}), o que exige armazenar senhas sem hash. Formato armazenado:
 * {@code pbkdf2$<iteracoes>$<salt base64>$<hash base64>}.</p>
 */
public final class HashSenha {

    private static final String ALGORITMO = "PBKDF2WithHmacSHA256";
    private static final int ITERACOES = 210_000;
    private static final int TAMANHO_SALT = 16;
    private static final int TAMANHO_HASH_BITS = 256;
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private HashSenha() {
    }

    /** Gera o valor a ser gravado na coluna {@code senha_hash}. */
    public static String gerar(String senha) {
        byte[] salt = new byte[TAMANHO_SALT];
        ALEATORIO.nextBytes(salt);
        byte[] hash = derivar(senha, salt, ITERACOES);
        Base64.Encoder b64 = Base64.getEncoder();
        return "pbkdf2$" + ITERACOES + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(hash);
    }

    /**
     * Verifica a senha contra o valor armazenado, com comparação em tempo constante.
     * Valor armazenado nulo ou mal formado resulta em {@code false} (nunca em acesso liberado).
     */
    public static boolean verificar(String senha, String armazenado) {
        if (senha == null || armazenado == null) {
            return false;
        }
        String[] partes = armazenado.split("\\$");
        if (partes.length != 4 || !"pbkdf2".equals(partes[0])) {
            return false;
        }
        try {
            int iteracoes = Integer.parseInt(partes[1]);
            byte[] salt = Base64.getDecoder().decode(partes[2]);
            byte[] esperado = Base64.getDecoder().decode(partes[3]);
            byte[] calculado = derivar(senha, salt, iteracoes);
            return MessageDigest.isEqual(esperado, calculado);
        } catch (IllegalArgumentException e) { // número ou Base64 inválido
            return false;
        }
    }

    private static byte[] derivar(String senha, byte[] salt, int iteracoes) {
        try {
            KeySpec spec = new PBEKeySpec(senha.toCharArray(), salt, iteracoes, TAMANHO_HASH_BITS);
            return SecretKeyFactory.getInstance(ALGORITMO).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            // Algoritmo obrigatório em todo JDK; se faltar é erro de ambiente, não de usuário.
            throw new IllegalStateException("PBKDF2 indisponível no JDK", e);
        }
    }

    /** Uso: {@code java br.facens.autenticacao.HashSenha <senha>} para gerar o hash de um usuário. */
    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Uso: java br.facens.autenticacao.HashSenha <senha>");
            System.exit(2);
        }
        System.out.println(gerar(args[0]));
    }
}
