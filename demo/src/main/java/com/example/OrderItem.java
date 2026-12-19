package com.example;

import com.fasterxml.jackson.annotation.JsonIgnore;

public class OrderItem{
    private long id;
    private long orderId;
    private long productId;
    private int quantity;
    private double priceAtMoment;

    public OrderItem(long productId, int quantity, double priceAtMoment) {
        this.productId = productId;
        this.quantity = quantity;
        this.priceAtMoment = priceAtMoment;
    }
    public OrderItem(long id, long orderId, long productId, int quantity, double priceAtMoment) {
        this.id = id;
        this.orderId = orderId;
        this.productId = productId;
        this.quantity = quantity;
        this.priceAtMoment = priceAtMoment;
    }

    @JsonIgnore
    public long getId() { return id; }
    @JsonIgnore
    public long getOrderId() { return orderId; }
    public long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public double getPriceAtMoment() { return priceAtMoment; }

    @Override
    public String toString() {
        return "OrderItem{productId=" + productId + ", quantity=" + quantity + ", priceAtMoment=" + priceAtMoment + "}";
    }
}
