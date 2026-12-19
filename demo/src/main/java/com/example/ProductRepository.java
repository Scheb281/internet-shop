package com.example;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ProductRepository {
    private final Database database;

    public ProductRepository(Database database) {
        this.database = database;
    }

    public void createTable() throws SQLException {
        String sql = """
            IF OBJECT_ID('products', 'U') IS NULL
            CREATE TABLE products (
                id INT PRIMARY KEY IDENTITY(1, 1),
                name NVARCHAR(255) NOT NULL,
                price REAL NOT NULL,
                stock INT NOT NULL DEFAULT 0
            );
            """;
        try (Connection conn = database.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    public int count() throws SQLException {
        String sql = "SELECT COUNT(*) FROM products";
        try (Connection conn = database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getInt(1);
            }
            return 0;
        }
    }
    
    public void insertInitialProducts() throws SQLException {
        String sql = """
            INSERT INTO products (name, price, stock) VALUES
            (N'Кофе', 350.0, 100),
            (N'Хлеб', 80.0, 50),
            (N'Молоко', 120.0, 30);
            """;
        try (Connection conn = database.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        }
    }

    public List<Product> findAll() throws SQLException {
        String sql = "SELECT id, name, price, stock FROM products ORDER BY id";
        List<Product> products = new ArrayList<>();

        try (Connection conn = database.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                products.add(mapProduct(rs));
            }
        }
        return products;
    }

    public Optional<Product> findById(long id) throws SQLException {
        try (Connection conn = database.getConnection()) {
            return findById(conn, id);
        }
    }

    public Optional<Product> findById(Connection conn, long id) throws SQLException {
        String sql = "SELECT id, name, price, stock FROM products WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next() ? Optional.of(mapProduct(rs)) : Optional.empty();
            }
        }
    }

    public boolean decreaseStock(Connection conn, long productId, int quantity) throws SQLException {
        // Проверка остатка и списание выполняются одним запросом.
        String sql = "UPDATE products SET stock = stock - ? WHERE id = ? AND stock >= ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, quantity);
            pstmt.setLong(2, productId);
            pstmt.setInt(3, quantity);
            return pstmt.executeUpdate() == 1;
        }
    }

    private Product mapProduct(ResultSet rs) throws SQLException {
        return new Product(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getDouble("price"),
            rs.getInt("stock")
        );
    }
}
