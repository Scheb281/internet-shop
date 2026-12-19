package com.example;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class OrderController {
    private final OrderRepository orders;
    private final OrderService orderService;

    public OrderController(OrderRepository orders, OrderService orderService) {
        this.orders = orders;
        this.orderService = orderService;
    }

    @GetMapping("/orders/{id}")
    public Order get(@PathVariable long id) throws SQLException {
        return orders.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ с ID " + id + " не найден."));
    }

    @GetMapping({"/orders", "/orders/"})
    public List<Order> search(@RequestParam(defaultValue = "") String customer) throws SQLException {
        if (customer.isBlank()) {
            throw badRequest("Укажите имя покупателя.");
        }
        return orders.findByCustomer(customer);
    }

    @PostMapping({"/orders", "/orders/"})
    @ResponseStatus(HttpStatus.CREATED)
    public OrderService.CreatedOrder create(@RequestBody JsonNode body) throws SQLException {
        // Проверяем имя и позиции до открытия транзакции.
        String customer = readCustomer(body.path("customer"));
        List<OrderService.RequestedItem> items = readItems(body.path("items"));
        return orderService.create(customer, items);
    }

    private static String readCustomer(JsonNode name) {
        if (!name.isTextual() || name.textValue().isBlank()) {
            throw badRequest("Укажите имя покупателя.");
        }
        String customer = name.textValue().strip();
        if (customer.length() > 255) {
            throw badRequest("Имя покупателя должно содержать до 255 символов.");
        }
        return customer;
    }

    private static List<OrderService.RequestedItem> readItems(JsonNode submittedItems) {
        if (!submittedItems.isArray() || submittedItems.isEmpty()) {
            throw badRequest("Добавьте хотя бы один товар.");
        }

        List<OrderService.RequestedItem> items = new ArrayList<>();
        for (JsonNode item : submittedItems) {
            JsonNode productId = item.path("productId");
            JsonNode quantity = item.path("quantity");
            if (!productId.isIntegralNumber() || !productId.canConvertToLong() || productId.longValue() <= 0) {
                throw badRequest("Поле productId должно быть положительным целым числом.");
            }
            if (!quantity.isIntegralNumber() || !quantity.canConvertToInt() || quantity.intValue() <= 0) {
                throw badRequest("Поле quantity должно быть положительным целым числом.");
            }
            items.add(new OrderService.RequestedItem(productId.longValue(), quantity.intValue()));
        }
        return items;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
