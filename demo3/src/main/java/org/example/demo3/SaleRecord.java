package org.example.demo3;

import java.util.Date;

public class SaleRecord {
    private int saleId;
    private int orderId;
    private Date saleDate;
    private double totalAmount;

    public SaleRecord(int saleId, int orderId, Date saleDate, double totalAmount) {
        this.saleId = saleId;
        this.orderId = orderId;
        this.saleDate = saleDate;
        this.totalAmount = totalAmount;
    }

    public double getTotal() {
        return totalAmount;
    }

    public Date getDate() {
        return saleDate;
    }

    public int getSaleId() { return saleId; }
    public int getOrderId() { return orderId; }
    public double getTotalAmount() { return totalAmount; }
}