package com.example;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class OrderRepository {
    private final Database database;

    public OrderRepository(Database database) {
        this.database = database;
    }

    public void createTableAndItems() throws SQLException {
        String createOrdersSql = """
            IF OBJECT_ID('orders', 'U') IS NULL
            CREATE TABLE orders (
                id INT PRIMARY KEY IDENTITY(1, 1),
                customer NVARCHAR(255) NOT NULL,
                total REAL NOT NULL,
                created_at DATETIME DEFAULT GETDATE()
            );
            """;

        String createOrderItemsSql = """
            IF OBJECT_ID('order_items', 'U') IS NULL
            CREATE TABLE order_items (
                id INT PRIMARY KEY IDENTITY(1, 1),
                order_id INT NOT NULL REFERENCES orders(id),
                product_id INT NOT NULL REFERENCES products(id),
                quantity INT NOT NULL,
                price_at_moment REAL NOT NULL
            );
            """;

        try (Connection conn = database.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createOrdersSql);
            stmt.execute(createOrderItemsSql);
        }
    }

    public long createOrder(Connection conn, String customer, double total) throws SQLException{
        String sql = "INSERT INTO orders (customer, total) VALUES (?, ?)";
        
        try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, customer);
            pstmt.setDouble(2, total);

            int affectedRows = pstmt.executeUpdate();
            if (affectedRows == 0) {
                throw new SQLException("Не удалось создать заказ, ни одна строка не добавлена.");
            }

            try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    return generatedKeys.getLong(1);
                } else {
                    throw new SQLException("Не удалось получить ID созданного заказа.");
                }
            }
        }
    }

    public void createOrderItem(Connection conn, long orderId, long productId, int quantity, double priceAtMoment) throws SQLException {
        String sql = "INSERT INTO order_items (order_id, product_id, quantity, price_at_moment) VALUES (?, ?, ?, ?)";

        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, orderId);
            pstmt.setLong(2, productId);
            pstmt.setInt(3, quantity);
            pstmt.setDouble(4, priceAtMoment);

            pstmt.executeUpdate();
        }
    }
    public List<OrderItem> findItemsByOrderId(long orderId) throws SQLException {
        String sql = "SELECT product_id, quantity, price_at_moment FROM order_items WHERE order_id = ?";
        List<OrderItem> items = new ArrayList<>();

        try (Connection conn = database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, orderId);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    items.add(new OrderItem(
                        rs.getLong("product_id"),
                        rs.getInt("quantity"),
                        rs.getDouble("price_at_moment")
                    ));
                }
            }
        }
        return items;
    }

    public List<Order> findByCustomer(String customer) throws SQLException {
        String sql = "SELECT id, customer, total, created_at FROM orders WHERE customer = ? ORDER BY created_at DESC";
        List<Order> orders = new ArrayList<>();

        try (Connection conn = database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, customer);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Order order = mapOrderRow(rs);
                    order.setItems(findItemsByOrderId(order.getId()));
                    orders.add(order);
                }
            }
        }
        return orders;
    }

    public Optional<Order> findById(long id) throws SQLException {
        String sql = "SELECT id, customer, total, created_at FROM orders WHERE id = ?";

        try (Connection conn = database.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setLong(1, id);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Order order = mapOrderRow(rs);
                    order.setItems(findItemsByOrderId(order.getId()));
                    return Optional.of(order);
                }
                return Optional.empty();
            }
        }
    }

    private Order mapOrderRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        LocalDateTime createdAt = (ts != null) ? ts.toLocalDateTime() : null;

        return new Order(
            rs.getLong("id"),
            rs.getString("customer"),
            rs.getDouble("total"),
            createdAt
        );
    }
}