package com.example;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class Database{
    private final String url;
    private final Properties connectionProperties;

    public Database(String url) {
        this(url, new Properties());
    }

    private Database(String url, Properties connectionProperties) {
        this.url = url;
        this.connectionProperties = connectionProperties;
    }

    public static Database fromEnvironment() {
        String url = System.getenv("SHOP_DB_URL");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("Укажите JDBC URL SQL Server в переменной SHOP_DB_URL.");
        }

        Properties properties = new Properties();
        String user = System.getenv("SHOP_DB_USER");
        String password = System.getenv("SHOP_DB_PASSWORD");
        if (user != null) {
            properties.setProperty("user", user);
        }
        if (password != null) {
            properties.setProperty("password", password);
        }
        return new Database(url, properties);
    }

    public Connection getConnection() throws SQLException{
        return DriverManager.getConnection(url, connectionProperties);
    }

    public void init() throws SQLException {
        ProductRepository productRepo = new ProductRepository(this);
        OrderRepository orderRepo = new OrderRepository(this);

        productRepo.createTable();
        orderRepo.createTableAndItems();

        if (productRepo.count() == 0) {
            productRepo.insertInitialProducts();
        }
    }
}
