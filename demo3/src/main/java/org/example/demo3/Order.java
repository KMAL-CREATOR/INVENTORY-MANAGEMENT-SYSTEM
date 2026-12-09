package org.example.demo3;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class Order {
    private int orderId;
    private String customerName;
    private Date orderDate;
    private OrderStatus status;
    private List<OrderLine> lines;
    private double totalAmount;
    private String cancelReason;

    public Order(int orderId, String customerName, Date orderDate, OrderStatus status) {
        this.orderId = orderId;
        this.customerName = customerName;
        this.orderDate = orderDate;
        this.status = status;
        this.lines = new ArrayList<>();
        this.totalAmount = 0.0;
    }

    public void addLine(OrderLine line) {
        lines.add(line);
        calculateTotal();
    }

    public double calculateTotal() {
        double sum = 0.0;
        for (OrderLine l : lines) {
            sum += l.getSubtotal();
        }
        this.totalAmount = sum;
        return this.totalAmount;
    }

    public void setStatus(OrderStatus s) {
        this.status = s;
    }

    public void setTotalAmount(double totalAmount) {
        this.totalAmount = totalAmount;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public List<OrderLine> getLines() {
        return lines;
    }

    public int getOrderId() { return orderId; }
    public String getCustomerName() { return customerName; }
    public Date getOrderDate() { return orderDate; }
    public OrderStatus getStatus() { return status; }
    public double getTotalAmount() { return totalAmount; }
    public String getCancelReason() { return cancelReason; }

    @Override
    public String toString() {
        return "Order #" + orderId + " | " + customerName + " | $" + String.format(java.util.Locale.US, "%.2f", totalAmount) + " [" + status + "]";
    }
}
