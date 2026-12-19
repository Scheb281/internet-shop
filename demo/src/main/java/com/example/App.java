package com.example;

import java.sql.SQLException;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class App {
    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
    }

    @Bean
    Database database() throws SQLException {
        Database database = Database.fromEnvironment();
        database.init();
        return database;
    }

    @Bean
    ProductRepository productRepository(Database database) {
        return new ProductRepository(database);
    }

    @Bean
    OrderRepository orderRepository(Database database) {
        return new OrderRepository(database);
    }
}
