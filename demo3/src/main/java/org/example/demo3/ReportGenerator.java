package org.example.demo3;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ReportGenerator {
    private final InventoryManager manager;
    private final List<SaleRecord> sales;

    public ReportGenerator(InventoryManager manager, List<SaleRecord> sales) {
        this.manager = manager;
        this.sales = sales;
    }

    public String stockReport() {
        StringBuilder sb = new StringBuilder("=== STOCK REPORT ===\n");
        for (Item item : manager.getAllItems()) {
            sb.append(String.format(Locale.US, "%s | %s | Qty: %d | Price: %.2f | Value: %.2f%n",
                    item.getItemId(), item.getName(), item.getQuantity(), item.getPrice(), item.getTotalValue()));
        }
        return sb.toString();
    }

    public String salesReport(Date from, Date to) {
        StringBuilder sb = new StringBuilder("=== SALES REPORT ===\n");
        double sum = 0.0;
        for (SaleRecord s : sales) {
            boolean afterFrom = (from == null) || !s.getDate().before(from);
            boolean beforeTo = (to == null) || !s.getDate().after(to);
            if (afterFrom && beforeTo) {
                sb.append(String.format(Locale.US, "Order #%d | Total: %.2f | Date: %s%n",
                        s.getOrderId(), s.getTotal(), s.getDate()));
                sum += s.getTotal();
            }
        }
        sb.append(String.format(Locale.US, "Total Sales: %.2f%n", sum));
        return sb.toString();
    }

    public String lowStockReport() {
        StringBuilder sb = new StringBuilder("=== LOW STOCK REPORT ===\n");
        for (Item item : manager.getLowStockItems()) {
            sb.append(String.format(Locale.US, "%s | %s | Qty: %d (Reorder: %d)%n",
                    item.getItemId(), item.getName(), item.getQuantity(), item.getReorderLevel()));
        }
        return sb.toString();
    }

    public String exportToCSV(String path) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(path))) {
            pw.println("SKU,Name,Category,Price,Quantity,ReorderLevel,TotalValue");
            for (Item item : manager.getAllItems()) {
                pw.printf(Locale.US, "%s,%s,%s,%.2f,%d,%d,%.2f%n",
                        item.getItemId(),
                        item.getName().replace(",", " "),
                        item.getCategory().replace(",", " "),
                        item.getPrice(),
                        item.getQuantity(),
                        item.getReorderLevel(),
                        item.getTotalValue());
            }
            return "Exported successfully to " + path;
        } catch (IOException e) {
            return "Export failed: " + e.getMessage();
        }
    }
}