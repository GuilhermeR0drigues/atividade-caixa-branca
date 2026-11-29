package br.facens.autenticacao;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Abstração de "onde vem a conexão".
 *
 * <p>CORREÇÃO (E1-17): no legado, {@code autenticar} chamava diretamente
 * {@code DriverManager} com URL fixa, o que impedia testar a classe sem um MySQL real.
 * Com esta interface a dependência é injetada no construtor e pode ser substituída por um
 * test double (banco falso, conexão que falha etc.).</p>
 */
@FunctionalInterface
public interface FonteConexao {

    /**
     * Obtém uma conexão nova. Quem chama é responsável por fechá-la.
     *
     * @throws SQLException se o banco estiver inacessível
     */
    Connection obter() throws SQLException;
}
