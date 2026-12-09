package org.example.demo3;

public class OrderRequest {
    private int orderId;
    private int productId;
    private int requestedQty;

    public OrderRequest(int orderId, int productId, int requestedQty) {
        this.orderId = orderId;
        this.productId = productId;
        this.requestedQty = requestedQty;
    }

    public int getOrderId() {
        return orderId;
    }

    public int getProductId() {
        return productId;
    }

    public int getRequestedQty() {
        return requestedQty;
    }

    @Override
    public String toString() {
        return "Order #" + orderId + " | Prod ID: " + productId + " | Qty: " + requestedQty;
    }
}