package bikeshop.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;


public class DataConnection {

    private static final String URL = System.getenv().getOrDefault(
            "DB_URL",
            "jdbc:mysql://localhost:3306/bikeshop?useSSL=false&allowPublicKeyRetrieval=true"
    );
    private static final String USER = System.getenv().getOrDefault("DB_USER", "root");
    private static final String PASSWORD = System.getenv("DB_PASSWORD");

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new ExceptionInInitializerError("Driver JDBC não encontrado: " + e.getMessage());
        }
    }


    public static Connection getConnection() throws SQLException {
        if (PASSWORD == null) {
            throw new SQLException("Variável de ambiente DB_PASSWORD não está definida");
        }
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}