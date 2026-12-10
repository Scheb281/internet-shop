package com.example;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Order {
    private long id;
    private String customer;
    private double total;
    private LocalDateTime createdAt;
    private List<OrderItem> items;

    public Order(long id, String customer, double total, LocalDateTime createdAt) {
        this(id, customer, total, createdAt, new ArrayList<>());
    }

    public Order(long id, String customer, double total, LocalDateTime createdAt, List<OrderItem> items) {
        this.id = id;
        this.customer = customer;
        this.total = total;
        this.createdAt = createdAt;
        this.items = items;
    }

    public long getId() { return id; }
    public String getCustomer() { return customer; }
    public double getTotal() { return total; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }

    @Override
    public String toString() {
        return "Order{id=" + id + ", customer='" + customer + "', total=" + total +
               ", createdAt=" + createdAt + ", items=" + items + "}";
    }
}