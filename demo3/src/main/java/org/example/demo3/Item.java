package org.example.demo3;

public class Item {
    private String itemId; // يمثل الـ SKU في قاعدة البيانات (مثل ITM-101)
    private String name;
    private String category;
    private double price;
    private int quantity;
    private int reorderLevel;

    public Item(String itemId, String name, String category, double price, int quantity, int reorderLevel) {
        this.itemId = itemId;
        this.name = name;
        this.category = category;
        this.price = price;
        this.quantity = quantity;
        this.reorderLevel = reorderLevel;
    }

    public boolean isLowStock() {
        return quantity <= reorderLevel;
    }

    public void increaseStock(int qty) {
        if (qty > 0) {
            this.quantity += qty;
        }
    }

    public boolean decreaseStock(int qty) {
        if (qty <= 0 || qty > this.quantity) {
            return false;
        }
        this.quantity -= qty;
        return true;
    }

    public double getTotalValue() {
        return price * quantity;
    }

    public String getItemId() {
        return itemId;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public double getPrice() {
        return price;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getReorderLevel() {
        return reorderLevel;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public void setReorderLevel(int reorderLevel) {
        this.reorderLevel = reorderLevel;
    }

    @Override
    public String toString() {
        return itemId + " - " + name + " (" + quantity + " in stock)";
    }
}