package com.example;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class Database{
    private final String url;

    public Database(String url) {
        this.url = url;
    }

    public Connection getConnection() throws SQLException{
        return DriverManager.getConnection(url);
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