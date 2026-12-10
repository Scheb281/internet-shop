package com.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.util.List;

public class ProductsHandler implements HttpHandler {
    private final ProductRepository productRepository;

    public ProductsHandler(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpUtils.sendError(exchange, 405, "Метод " + exchange.getRequestMethod() + " не поддерживается. Используйте GET.");
            return;
        }

        try {
            List<Product> products = productRepository.findAll();
            HttpUtils.sendJson(exchange, 200, HttpUtils.productsToJson(products));
        } catch (Exception e) {
            HttpUtils.sendError(exchange, 500, "Ошибка при получении списка товаров: " + e.getMessage());
        }
    }
}