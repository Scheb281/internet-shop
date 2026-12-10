package com.example;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

public class ControlTests {
    private static final String BASE_URL = "http://localhost:8080";
    private static final String DB_URL = "jdbc:sqlserver://localhost:1433;databaseName=internet-shop;user=java-shop;password=1234511;encrypt=true;trustServerCertificate=true;";

    public static void main(String[] args) throws Exception {
        HttpClient client = HttpClient.newHttpClient();

        System.out.println("=== 7.1. Успешный заказ ===");

        String body71 = "{\"customer\":\"Иван\",\"items\":[{\"productId\":1,\"quantity\":2},{\"productId\":2,\"quantity\":3}]}";
        HttpResponse<String> res71 = sendPost(client, "/orders", body71);
        
        System.out.println("Статус: " + res71.statusCode() + " (ожидается 201) | Ответ: " + res71.body());

        HttpResponse<String> prod1 = sendGet(client, "/products/1");
        System.out.println("Товар 1 после заказа: " + prod1.body() + " (ожидается stock: 98)");

        System.out.println("\n=== 7.2. Нехватка товара после первого списания (откат транзакции) ===");
        String body72 = "{\"customer\":\"Петр\",\"items\":[{\"productId\":1,\"quantity\":1},{\"productId\":3,\"quantity\":99999}]}";
        HttpResponse<String> res72 = sendPost(client, "/orders", body72);
        System.out.println("Статус: " + res72.statusCode() + " (ожидается 409) | Ответ: " + res72.body());
        System.out.println("Остатки после 7.2: " + sendGet(client, "/products").body());

        System.out.println("\n=== 7.3. Отсутствующий товар (откат транзакции) ===");
        String body73 = "{\"customer\":\"Иван\",\"items\":[{\"productId\":1,\"quantity\":1},{\"productId\":9999,\"quantity\":1}]}";
        HttpResponse<String> res73 = sendPost(client, "/orders", body73);
        System.out.println("Статус: " + res73.statusCode() + " (ожидается 404) | Ответ: " + res73.body());
        System.out.println("Остатки после 7.3: " + sendGet(client, "/products").body());

        System.out.println("\n=== 7.4. Некорректные данные (3 запроса -> 400) ===");
        HttpResponse<String> res74a = sendPost(client, "/orders", "");
        System.out.println("7.4a (пустое тело) -> Статус: " + res74a.statusCode() + " | " + res74a.body());

        HttpResponse<String> res74b = sendPost(client, "/orders", "{\"customer\":\"Иван\",\"items\":[]}");
        System.out.println("7.4b (пустой items) -> Статус: " + res74b.statusCode() + " | " + res74b.body());

        HttpResponse<String> res74c = sendPost(client, "/orders", "{\"customer\":\"\",\"items\":[{\"productId\":1,\"quantity\":1}]}");
        System.out.println("7.4c (пустой customer) -> Статус: " + res74c.statusCode() + " | " + res74c.body());

        System.out.println("\n=== 7.5. Чтение данных и повторная инициализация ===");
        HttpResponse<String> order1 = sendGet(client, "/orders/1");
        System.out.println("GET /orders/1 -> Статус: " + order1.statusCode() + " | " + order1.body());

        String encodedName = URLEncoder.encode("Иван", StandardCharsets.UTF_8);
        HttpResponse<String> ivanOrders = sendGet(client, "/orders?customer=" + encodedName);
        System.out.println("GET /orders?customer=Иван -> Статус: " + ivanOrders.statusCode() + " | " + ivanOrders.body());

        Database db = new Database(DB_URL);
        db.init();
        System.out.println("Товары после повторного db.init(): " + sendGet(client, "/products").body());
        System.out.println("Заказ 1 после повторного db.init(): " + sendGet(client, "/orders/1").body());
    }

    private static HttpResponse<String> sendPost(HttpClient client, String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<String> sendGet(HttpClient client, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}

