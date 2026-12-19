package com.example;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {
    public record RequestedItem(long productId, int quantity) {}
    public record CreatedOrder(long orderId, double total) {}

    private final Database database;
    private final ProductRepository products;
    private final OrderRepository orders;

    public OrderService(Database database, ProductRepository products, OrderRepository orders) {
        this.database = database;
        this.products = products;
        this.orders = orders;
    }

    public CreatedOrder create(String customer, List<RequestedItem> requestedItems) throws SQLException {
        try (Connection connection = database.getConnection()) {
            // Списание остатков и запись заказа идут в одной транзакции.
            connection.setAutoCommit(false);
            try {
                CreatedOrder order = writeOrder(connection, customer, requestedItems);
                // Фиксируем изменения после записи всех позиций.
                connection.commit();
                return order;
            } catch (SQLException | RuntimeException error) {
                try {
                    // При ошибке отменяем все изменения этой транзакции, включая предыдущие списания.
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    // Если откат тоже не удался, сохраняем исходную ошибку для диагностики.
                    rollbackError.addSuppressed(error);
                    throw rollbackError;
                }
                throw error;
            }
        }
    }

    private CreatedOrder writeOrder(Connection connection, String customer, List<RequestedItem> requestedItems)
            throws SQLException {
        double total = 0;
        List<OrderItem> items = new ArrayList<>();
        for (RequestedItem item : requestedItems) {
            long productId = item.productId();
            int quantity = item.quantity();
            Product product = products.findById(connection, productId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Товар с ID " + productId + " не найден."));
            if (!products.decreaseStock(connection, productId, quantity)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Недостаточно товара «" + product.getName() + "» на складе.");
            }

            // Сохраняем цену на момент покупки, чтобы она осталась в истории заказа.
            double price = product.getPrice();
            total += price * quantity;
            items.add(new OrderItem(productId, quantity, price));
        }

        // Сначала получаем номер заказа, затем привязываем к нему позиции.
        long orderId = orders.createOrder(connection, customer, total);
        for (OrderItem item : items) {
            orders.createOrderItem(connection, orderId, item.getProductId(), item.getQuantity(),
                    item.getPriceAtMoment());
        }
        return new CreatedOrder(orderId, total);
    }
}
