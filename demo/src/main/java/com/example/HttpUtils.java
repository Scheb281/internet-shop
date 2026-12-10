package com.example;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

public class HttpUtils {
    public static void sendJson(HttpExchange exchange, int statusCode, String jsonBody) throws IOException {
        byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
    
    public static void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        String safeMessage = message == null ? "Unknown error" : message.replace("\"", "\\\"");
        sendJson(exchange, statusCode, "{\"error\":\"" + safeMessage + "\"}");
    }

        public static String productToJson(Product p) {
        return String.format(Locale.US,
                "{\"id\":%d,\"name\":\"%s\",\"price\":%.2f,\"stock\":%d}",
                p.getId(), escapeJson(p.getName()), p.getPrice(), p.getStock());
    }

    public static String productsToJson(List<Product> products) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < products.size(); i++) {
            sb.append(productToJson(products.get(i)));
            if (i < products.size() - 1) sb.append(",");
        }
        sb.append("]");
        return sb.toString();
    }

    public static String orderToJson(Order o) {
        StringBuilder itemsSb = new StringBuilder("[");
        List<OrderItem> items = o.getItems();
        for (int i = 0; i < items.size(); i++) {
            OrderItem item = items.get(i);
            itemsSb.append(String.format(Locale.US,
                    "{\"productId\":%d,\"quantity\":%d,\"priceAtMoment\":%.2f}",
                    item.getProductId(), item.getQuantity(), item.getPriceAtMoment()));
            if (i < items.size() - 1) itemsSb.append(",");
        }
        itemsSb.append("]");

        String createdAtStr = o.getCreatedAt() != null ? o.getCreatedAt().toString() : "";
        return String.format(Locale.US,
                "{\"id\":%d,\"customer\":\"%s\",\"total\":%.2f,\"createdAt\":\"%s\",\"items\":%s}",
                o.getId(), escapeJson(o.getCustomer()), o.getTotal(), createdAtStr, itemsSb);
    }

    public static String ordersToJson(List<Order> orders) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < orders.size(); i++) {
            sb.append(orderToJson(orders.get(i)));
            if (i < orders.size() - 1) sb.append(",");
        }
        sb.append("]");
        return sb.toString();
    }

    private static String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
