package com.example;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.sql.SQLException;

public class App {
    public static void main(String[] args) throws IOException, SQLException {
        int port = Integer.parseInt(System.getenv().getOrDefault("SHOP_HTTP_PORT", "8080"));
        Database database = Database.fromEnvironment();
        database.init();

        ProductRepository products = new ProductRepository(database);
        OrderRepository orders = new OrderRepository(database);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/products", new ProductsHandler(products));
        server.createContext("/products/", new ProductByIdHandler(products));
        server.createContext("/orders", new OrderHandler(database, products, orders));
        server.start();
        System.out.println("HTTP API: http://127.0.0.1:" + server.getAddress().getPort());
    }
}
