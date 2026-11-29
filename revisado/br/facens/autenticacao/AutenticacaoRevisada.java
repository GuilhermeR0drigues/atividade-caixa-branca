package br.facens.autenticacao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Versão revisada de {@code AutenticacaoLegada}.
 *
 * <p>Contrato de {@link #autenticar(String, String)}:</p>
 * <ul>
 *   <li>{@code true}  — usuário existe e a senha confere com o hash armazenado;</li>
 *   <li>{@code false} — credenciais inválidas (usuário inexistente, senha errada, campo vazio
 *       ou maior que {@value #TAMANHO_MAXIMO} caracteres);</li>
 *   <li>{@link IllegalArgumentException} — argumento {@code null} (erro de quem chama);</li>
 *   <li>{@link FalhaAcessoDadosException} — falha de infraestrutura (banco fora, SQL/tabela
 *       inválida). Falha técnica NUNCA é convertida em "senha errada" nem em "acesso liberado".</li>
 * </ul>
 *
 * <p>Cada instância representa uma sessão de login e não é thread-safe
 * (guarda {@link #getUltimoUsuario()}); não compartilhe a mesma instância entre threads.</p>
 *
 * <p>Os códigos E1-xx nos comentários remetem às ocorrências da planilha
 * PLANO_DE_TESTE.xlsx (aba CAIXA BRANCO (ESTÁTICO)).</p>
 */
public class AutenticacaoRevisada {

    /** Limite de tamanho para usuário e senha (evita entradas abusivas). */
    public static final int TAMANHO_MAXIMO = 128;

    /** Tempo máximo de uma consulta, em segundos (E1-16). */
    static final int TIMEOUT_CONSULTA_SEGUNDOS = 5;

    // E1-06: consulta parametrizada; o valor do usuário nunca é concatenado na SQL.
    // E1-04: a senha não vai para a SQL; buscamos o hash e verificamos em Java.
    private static final String SQL_BUSCA_USUARIO =
            "SELECT nome, senha_hash FROM usuarios WHERE usuario = ?";

    // Hash fictício para gastar o mesmo tempo quando o usuário não existe
    // (reduz enumeração de usuários por diferença de tempo de resposta).
    private static final String HASH_FICTICIO = HashSenha.gerar("senha-ficticia-para-tempo-constante");

    private final FonteConexao fonteConexao; // E1-17: dependência injetada (testável)

    // E1-11: o atributo "autenticado" do legado foi removido; o resultado é calculado
    // a cada chamada e devolvido diretamente, sem estado residual entre tentativas.
    private String ultimoUsuario = "";

    /** Construtor principal: recebe a fonte de conexões (real ou test double). */
    public AutenticacaoRevisada(FonteConexao fonteConexao) {
        this.fonteConexao = Objects.requireNonNull(fonteConexao, "fonteConexao não pode ser nula");
    }

    /** Conveniência: conexões via {@link DriverManager} com a configuração informada (E1-03). */
    public AutenticacaoRevisada(ConfiguracaoBanco configuracao) {
        this(criarFonte(Objects.requireNonNull(configuracao, "configuracao não pode ser nula")));
    }

    /** Conveniência: lê DB_URL, DB_USER e DB_PASSWORD do ambiente. */
    public static AutenticacaoRevisada doAmbiente() {
        return new AutenticacaoRevisada(ConfiguracaoBanco.doAmbiente());
    }

    /**
     * Abre uma conexão nova. Quem chama DEVE fechá-la (preferencialmente com
     * try-with-resources).
     *
     * @return conexão aberta, nunca {@code null}
     * @throws FalhaAcessoDadosException se não for possível conectar (E1-05: antes o erro
     *         era ignorado e o método devolvia {@code null})
     */
    public Connection abrirConexao() {
        try {
            Connection conexao = fonteConexao.obter();
            if (conexao == null) { // E1-08: contrato "nunca null" garantido aqui
                throw new FalhaAcessoDadosException("A fonte de conexão devolveu null", null);
            }
            return conexao;
        } catch (SQLException e) {
            throw new FalhaAcessoDadosException("Não foi possível conectar ao banco de dados", e);
        }
    }

    /**
     * Verifica as credenciais. Veja o contrato completo no Javadoc da classe.
     *
     * @param usuario login do usuário (não nulo)
     * @param senha   senha em texto informada pelo usuário (não nula)
     * @return {@code true} se as credenciais forem válidas
     */
    public boolean autenticar(String usuario, String senha) {
        // E1-07: validação de entrada antes de qualquer acesso ao banco.
        if (usuario == null || senha == null) {
            throw new IllegalArgumentException("usuario e senha não podem ser nulos");
        }

        // E1-12: limpa o estado da tentativa anterior ANTES de tentar de novo.
        ultimoUsuario = "";

        if (!tamanhoValido(usuario) || !tamanhoValido(senha)) {
            return false;
        }

        // E1-10: try-with-resources fecha ResultSet, PreparedStatement e Connection
        // em qualquer saída (retorno normal ou exceção).
        try (Connection conexao = abrirConexao();
             PreparedStatement comando = conexao.prepareStatement(SQL_BUSCA_USUARIO)) {
            comando.setQueryTimeout(TIMEOUT_CONSULTA_SEGUNDOS);
            comando.setString(1, usuario);
            try (ResultSet resultado = comando.executeQuery()) {
                if (!resultado.next()) {
                    HashSenha.verificar(senha, HASH_FICTICIO); // tempo semelhante ao caso real
                    return false;
                }
                String nome = resultado.getString("nome");
                String hashArmazenado = resultado.getString("senha_hash");
                if (resultado.next()) {
                    // E1-15: login deve ser único; duplicidade é inconsistência de dados.
                    throw new FalhaAcessoDadosException("Mais de um registro para o mesmo usuário", null);
                }
                if (!HashSenha.verificar(senha, hashArmazenado)) {
                    return false;
                }
                ultimoUsuario = nome;
                return true;
            }
        } catch (SQLException e) {
            // E1-09: nada de catch vazio; a falha é propagada com a causa original.
            throw new FalhaAcessoDadosException("Falha ao consultar as credenciais", e);
        }
    }

    /** Nome do último usuário autenticado com sucesso nesta instância; vazio se a última tentativa falhou. */
    public String getUltimoUsuario() {
        return ultimoUsuario;
    }

    private static boolean tamanhoValido(String valor) {
        return !valor.isBlank() && valor.length() <= TAMANHO_MAXIMO;
    }

    private static FonteConexao criarFonte(ConfiguracaoBanco c) {
        return () -> DriverManager.getConnection(c.getUrl(), c.getUsuario(), c.getSenha());
    }
}
