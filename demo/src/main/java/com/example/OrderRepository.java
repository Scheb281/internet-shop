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
    private static final String SELECT_ORDERS_WITH_ITEMS = """
            SELECT o.id AS order_id, o.customer, o.total, o.created_at,
                   i.product_id, i.quantity, i.price_at_moment
            FROM orders o
            LEFT JOIN order_items i ON i.order_id = o.id
            """;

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

    public long createOrder(Connection conn, String customer, double total) throws SQLException {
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

    public List<Order> findByCustomer(String customer) throws SQLException {
        String sql = SELECT_ORDERS_WITH_ITEMS + """
                WHERE o.customer = ?
                ORDER BY o.created_at DESC, o.id DESC, i.id
                """;
        try (Connection conn = database.getConnection();
             PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, customer);
            return readOrders(statement);
        }
    }

    public Optional<Order> findById(long id) throws SQLException {
        String sql = SELECT_ORDERS_WITH_ITEMS + "WHERE o.id = ? ORDER BY i.id";
        try (Connection conn = database.getConnection();
             PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setLong(1, id);
            return readOrders(statement).stream().findFirst();
        }
    }

    private List<Order> readOrders(PreparedStatement statement) throws SQLException {
        List<Order> orders = new ArrayList<>();
        Order current = null;
        try (ResultSet rows = statement.executeQuery()) {
            // Строки с позициями одного заказа идут подряд.
            while (rows.next()) {
                long orderId = rows.getLong("order_id");
                if (current == null || current.getId() != orderId) {
                    current = mapOrder(rows);
                    orders.add(current);
                }

                long productId = rows.getLong("product_id");
                if (!rows.wasNull()) {
                    current.getItems().add(new OrderItem(productId, rows.getInt("quantity"),
                            rows.getDouble("price_at_moment")));
                }
            }
        }
        return orders;
    }

    private Order mapOrder(ResultSet row) throws SQLException {
        Timestamp timestamp = row.getTimestamp("created_at");
        LocalDateTime createdAt = timestamp == null ? null : timestamp.toLocalDateTime();
        return new Order(row.getLong("order_id"), row.getString("customer"),
                row.getDouble("total"), createdAt);
    }
}
