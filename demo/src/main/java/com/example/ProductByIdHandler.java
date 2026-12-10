package com.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.util.Optional;


public class ProductByIdHandler implements HttpHandler {
    private final ProductRepository productRepository;

    public ProductByIdHandler(ProductRepository rep){
        this.productRepository = rep;
    }


    @Override 
    public void handle(HttpExchange exchange) throws IOException{
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpUtils.sendError(exchange, 405, "Метод " + exchange.getRequestMethod() + " не поддерживается. Используйте GET.");
            return;
        }
        try {
            String path = exchange.getRequestURI().getPath();
            String idPart = path.substring("/products/".length());
            long id = Long.parseLong(idPart);

            Optional<Product> productOpt = productRepository.findId(id);
            if (productOpt.isPresent()) {
                HttpUtils.sendJson(exchange, 200, HttpUtils.productToJson(productOpt.get()));
            } else {
                HttpUtils.sendError(exchange, 404, "Товар с ID " + id + " не найден.");
            }
        } catch (NumberFormatException e) {
            HttpUtils.sendError(exchange, 400, "Некорректный формат ID товара.");
        } catch (Exception e) {
            HttpUtils.sendError(exchange, 500, "Ошибка сервера: " + e.getMessage());
        }
    }
}
