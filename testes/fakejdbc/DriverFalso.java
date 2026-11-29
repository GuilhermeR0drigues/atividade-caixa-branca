package fakejdbc;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Driver JDBC falso (test double). Implementa Connection, Statement, PreparedStatement e
 * ResultSet com {@link Proxy} dinâmico, suportando apenas os métodos usados pelo código
 * em teste. Qualquer outro método lança {@link SQLFeatureNotSupportedException}, para
 * que um uso inesperado apareça como falha visível no teste.
 */
public final class DriverFalso implements Driver {

    @Override
    public boolean acceptsURL(String url) {
        return url != null && (url.startsWith("jdbc:mysql:") || url.startsWith("jdbc:fake:"));
    }

    @Override
    public Connection connect(String url, Properties info) throws SQLException {
        if (!acceptsURL(url)) {
            return null; // contrato JDBC: URL de outro driver
        }
        BancoFalso.ultimaUrl = url;
        if (!BancoFalso.disponivel) {
            SQLException e = new SQLException("Communications link failure (banco indisponível)", "08S01");
            BancoFalso.ultimoErro = e.getSQLState() + " " + e.getMessage();
            throw e;
        }
        BancoFalso.conexoesAbertas++;
        return criarConexao();
    }

    // ---------------------------------------------------------------- Connection

    private static Connection criarConexao() {
        boolean[] fechada = {false};
        InvocationHandler h = (proxy, metodo, args) -> {
            switch (metodo.getName()) {
                case "createStatement":
                    verificarAberta(fechada[0]);
                    BancoFalso.comandosAbertos++;
                    return criarStatement();
                case "prepareStatement":
                    verificarAberta(fechada[0]);
                    BancoFalso.comandosAbertos++;
                    return criarPreparedStatement((String) args[0]);
                case "close":
                    if (!fechada[0]) {
                        fechada[0] = true;
                        BancoFalso.conexoesFechadas++;
                    }
                    return null;
                case "isClosed":
                    return fechada[0];
                default:
                    return metodoObjetoOuErro(proxy, metodo.getName(), args, "Connection");
            }
        };
        return (Connection) Proxy.newProxyInstance(DriverFalso.class.getClassLoader(),
                new Class<?>[] {Connection.class}, h);
    }

    // ----------------------------------------------------------------- Statement

    private static Statement criarStatement() {
        boolean[] fechado = {false};
        InvocationHandler h = (proxy, metodo, args) -> {
            switch (metodo.getName()) {
                case "executeQuery":
                    verificarAberta(fechado[0]);
                    String sql = (String) args[0];
                    BancoFalso.registrarSql(sql);
                    return criarResultSet(executar(sql, List.of()));
                case "close":
                    if (!fechado[0]) {
                        fechado[0] = true;
                        BancoFalso.comandosFechados++;
                    }
                    return null;
                case "isClosed":
                    return fechado[0];
                default:
                    return metodoObjetoOuErro(proxy, metodo.getName(), args, "Statement");
            }
        };
        return (Statement) Proxy.newProxyInstance(DriverFalso.class.getClassLoader(),
                new Class<?>[] {Statement.class}, h);
    }

    private static PreparedStatement criarPreparedStatement(String sql) {
        boolean[] fechado = {false};
        List<String> params = new ArrayList<>();
        InvocationHandler h = (proxy, metodo, args) -> {
            switch (metodo.getName()) {
                case "setString":
                    int indice = (Integer) args[0];
                    while (params.size() < indice) {
                        params.add(null);
                    }
                    params.set(indice - 1, (String) args[1]);
                    return null;
                case "setQueryTimeout":
                    return null;
                case "executeQuery":
                    verificarAberta(fechado[0]);
                    if (args != null && args.length > 0) {
                        throw new SQLException("executeQuery(String) não pode ser usado em PreparedStatement");
                    }
                    BancoFalso.registrarSql(sql + "  -- parâmetros=" + params);
                    return criarResultSet(executar(sql, params));
                case "close":
                    if (!fechado[0]) {
                        fechado[0] = true;
                        BancoFalso.comandosFechados++;
                    }
                    return null;
                case "isClosed":
                    return fechado[0];
                default:
                    return metodoObjetoOuErro(proxy, metodo.getName(), args, "PreparedStatement");
            }
        };
        return (PreparedStatement) Proxy.newProxyInstance(DriverFalso.class.getClassLoader(),
                new Class<?>[] {PreparedStatement.class}, h);
    }

    // ----------------------------------------------------------------- ResultSet

    private static ResultSet criarResultSet(MiniSql.Resultado resultado) {
        BancoFalso.resultadosAbertos++;
        int[] cursor = {-1};
        boolean[] fechado = {false};
        InvocationHandler h = (proxy, metodo, args) -> {
            switch (metodo.getName()) {
                case "next":
                    verificarAberta(fechado[0]);
                    cursor[0]++;
                    return cursor[0] < resultado.linhas().size();
                case "getString":
                    verificarAberta(fechado[0]);
                    if (cursor[0] < 0 || cursor[0] >= resultado.linhas().size()) {
                        throw new SQLException("Cursor fora de uma linha válida");
                    }
                    Map<String, String> linha = resultado.linhas().get(cursor[0]);
                    String coluna = ((String) args[0]).toLowerCase();
                    if (!linha.containsKey(coluna)) {
                        throw new SQLException("Column '" + coluna + "' not found", "S0022");
                    }
                    return linha.get(coluna);
                case "close":
                    if (!fechado[0]) {
                        fechado[0] = true;
                        BancoFalso.resultadosFechados++;
                    }
                    return null;
                case "isClosed":
                    return fechado[0];
                default:
                    return metodoObjetoOuErro(proxy, metodo.getName(), args, "ResultSet");
            }
        };
        return (ResultSet) Proxy.newProxyInstance(DriverFalso.class.getClassLoader(),
                new Class<?>[] {ResultSet.class}, h);
    }

    // ---------------------------------------------------------------- auxiliares

    private static MiniSql.Resultado executar(String sql, List<String> params) throws SQLException {
        try {
            return MiniSql.executar(sql, params);
        } catch (SQLException e) {
            BancoFalso.ultimoErro = e.getSQLState() + " " + e.getMessage();
            throw e;
        }
    }

    private static void verificarAberta(boolean fechado) throws SQLException {
        if (fechado) {
            throw new SQLException("Objeto JDBC já fechado");
        }
    }

    private static Object metodoObjetoOuErro(Object proxy, String nome, Object[] args, String tipo)
            throws SQLException {
        switch (nome) {
            case "toString":
                return "Fake" + tipo + "@" + Integer.toHexString(System.identityHashCode(proxy));
            case "hashCode":
                return System.identityHashCode(proxy);
            case "equals":
                return proxy == args[0];
            default:
                throw new SQLFeatureNotSupportedException(tipo + "." + nome + " não suportado pelo driver falso");
        }
    }

    // ------------------------------------------------------- contrato do Driver

    @Override
    public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
        return new DriverPropertyInfo[0];
    }

    @Override
    public int getMajorVersion() {
        return 1;
    }

    @Override
    public int getMinorVersion() {
        return 0;
    }

    @Override
    public boolean jdbcCompliant() {
        return false;
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException();
    }
}
