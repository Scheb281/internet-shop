package com.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OrderHandler implements HttpHandler {
    private final Database database;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;

    private static class ProductNotFoundException extends Exception {
        public ProductNotFoundException(String message) { super(message); }
    }

    private static class InsufficientStockException extends Exception {
        public InsufficientStockException(String message) { super(message); }
    }

    public OrderHandler(Database database, ProductRepository productRepository, OrderRepository orderRepository) {
        this.database = database;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if ("POST".equalsIgnoreCase(method) && ("/orders".equals(path) || "/orders/".equals(path))) {
            handleCreateOrder(exchange);
        } else if ("GET".equalsIgnoreCase(method)) {
            if (path.startsWith("/orders/") && path.length() > "/orders/".length()) {
                handleGetOrderById(exchange, path);
            } else if ("/orders".equals(path) || "/orders/".equals(path)) {
                handleGetOrdersByCustomer(exchange);
            } else {
                HttpUtils.sendError(exchange, 404, "Маршрут не найден.");
            }
        } else {
            HttpUtils.sendError(exchange, 405, "Метод " + method + " не поддерживается.");
        }
    }

    private void handleCreateOrder(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String customer;
        List<OrderItem> requestedItems;

        try {
            customer = parseAndValidateCustomer(body);
            requestedItems = parseAndValidateItems(body);
        } catch (IllegalArgumentException e) {
            HttpUtils.sendError(exchange, 400, e.getMessage());
            return;
        }

        try (Connection conn = database.getConnection()) {
            conn.setAutoCommit(false);

            try {
                double total = 0.0;
                List<OrderItem> acceptedItems = new ArrayList<>();

                for (OrderItem reqItem : requestedItems) {
                    Optional<Product> productOpt = productRepository.findById(conn, reqItem.getProductId());
                    if (productOpt.isEmpty()) {
                        throw new ProductNotFoundException("Товар с идентификатором " + reqItem.getProductId() + " не найден.");
                    }

                    Product product = productOpt.get();

                    if (product.getStock() < reqItem.getQuantity()) {
                        throw new InsufficientStockException("Недостаточный остаток товара '" + product.getName() +
                                "' (ID: " + product.getId() + ", доступно: " + product.getStock() + ").");
                    }

                    try {
                        productRepository.decreaseStock(conn, product.getId(), reqItem.getQuantity());
                    } catch (IllegalStateException e) {
                        throw new InsufficientStockException("Недостаточный остаток товара '" + product.getName() +
                                "' (ID: " + product.getId() + ").");
                    }

                    double priceAtMoment = product.getPrice();
                    total += priceAtMoment * reqItem.getQuantity();
                    acceptedItems.add(new OrderItem(product.getId(), reqItem.getQuantity(), priceAtMoment));
                }

                long orderId = orderRepository.createOrder(conn, customer, total);

                for (OrderItem item : acceptedItems) {
                    orderRepository.createOrderItem(
                            conn,
                            orderId,
                            item.getProductId(),
                            item.getQuantity(),
                            item.getPriceAtMoment()
                    );
                }

                conn.commit();

                String responseJson = String.format(Locale.US, "{\"orderId\":%d,\"total\":%.2f}", orderId, total);
                HttpUtils.sendJson(exchange, 201, responseJson);

            } catch (ProductNotFoundException e) {
                safeRollback(conn);
                HttpUtils.sendError(exchange, 404, e.getMessage());
            } catch (InsufficientStockException e) {
                safeRollback(conn);
                HttpUtils.sendError(exchange, 409, e.getMessage());
            } catch (SQLException e) {
                safeRollback(conn);
                HttpUtils.sendError(exchange, 500, "Ошибка базы данных при оформлении заказа: " + e.getMessage());
            } finally {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            HttpUtils.sendError(exchange, 500, "Не удалось установить соединение с базой данных: " + e.getMessage());
        }
    }

    private void safeRollback(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException rollbackEx) {
            rollbackEx.printStackTrace();
        }
    }

    private String parseAndValidateCustomer(String json) {
        if (json == null || json.isBlank() || !json.trim().startsWith("{") || !json.trim().endsWith("}")) {
            throw new IllegalArgumentException("Некорректный формат JSON.");
        }
        Matcher m = Pattern.compile("\"customer\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        if (!m.find()) {
            throw new IllegalArgumentException("Отсутствует или некорректно поле customer.");
        }
        String customer = m.group(1).trim();
        if (customer.isEmpty()) {
            throw new IllegalArgumentException("Имя покупателя (customer) не может быть пустым.");
        }
        return customer;
    }

    private List<OrderItem> parseAndValidateItems(String json) {
        Matcher arrayMatcher = Pattern.compile("\"items\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL).matcher(json);
        if (!arrayMatcher.find()) {
            throw new IllegalArgumentException("Отсутствует или некорректен массив items.");
        }

        String itemsContent = arrayMatcher.group(1).trim();
        if (itemsContent.isEmpty()) {
            throw new IllegalArgumentException("Массив позиций items не может быть пустым.");
        }

        List<OrderItem> items = new ArrayList<>();
        Matcher objMatcher = Pattern.compile("\\{(.*?)\\}", Pattern.DOTALL).matcher(itemsContent);
        int matchedObjects = 0;

        while (objMatcher.find()) {
            matchedObjects++;
            String obj = objMatcher.group(1);

            Matcher pidMatcher = Pattern.compile("\"productId\"\\s*:\\s*([^,\\s}]+)").matcher(obj);
            Matcher qtyMatcher = Pattern.compile("\"quantity\"\\s*:\\s*([^,\\s}]+)").matcher(obj);

            if (!pidMatcher.find() || !qtyMatcher.find()) {
                throw new IllegalArgumentException("В каждой позиции обязательны поля productId и quantity.");
            }

            long productId;
            int quantity;
            try {
                productId = Long.parseLong(pidMatcher.group(1));
                quantity = Integer.parseInt(qtyMatcher.group(1));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Поля productId и quantity должны быть целыми числами.");
            }

            if (productId <= 0) {
                throw new IllegalArgumentException("Поле productId должно быть положительным целым числом.");
            }
            if (quantity <= 0) {
                throw new IllegalArgumentException("Поле quantity должно быть положительным целым числом.");
            }

            items.add(new OrderItem(productId, quantity, 0.0));
        }

        if (matchedObjects == 0) {
            throw new IllegalArgumentException("Массив items должен содержать корректные объекты позиций.");
        }

        return items;
    }

    private void handleGetOrderById(HttpExchange exchange, String path) throws IOException {
        try {
            String idPart = path.substring("/orders/".length());
            long id = Long.parseLong(idPart);

            Optional<Order> orderOpt = orderRepository.findById(id);
            if (orderOpt.isPresent()) {
                HttpUtils.sendJson(exchange, 200, HttpUtils.orderToJson(orderOpt.get()));
            } else {
                HttpUtils.sendError(exchange, 404, "Заказ с ID " + id + " не найден.");
            }
        } catch (NumberFormatException e) {
            HttpUtils.sendError(exchange, 400, "Некорректный ID заказа.");
        } catch (SQLException e) {
            HttpUtils.sendError(exchange, 500, "Ошибка базы данных: " + e.getMessage());
        }
    }

    private void handleGetOrdersByCustomer(HttpExchange exchange) throws IOException {
        String rawQuery = exchange.getRequestURI().getRawQuery();
        String customer = null;
        if (rawQuery != null) {
            for (String pair : rawQuery.split("&")) {
                String[] kv = pair.split("=", 2);
                if (kv.length == 2 && "customer".equals(kv[0])) {
                    customer = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                }
            }
        }

        if (customer == null || customer.isBlank()) {
            HttpUtils.sendError(exchange, 400, "Не указан параметр customer.");
            return;
        }

        try {
            List<Order> orders = orderRepository.findByCustomer(customer);
            HttpUtils.sendJson(exchange, 200, HttpUtils.ordersToJson(orders));
        } catch (SQLException e) {
            HttpUtils.sendError(exchange, 500, "Ошибка базы данных: " + e.getMessage());
        }
    }
}