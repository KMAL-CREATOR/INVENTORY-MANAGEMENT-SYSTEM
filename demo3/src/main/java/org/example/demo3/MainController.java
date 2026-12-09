package org.example.demo3;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainController {

    // --- بطاقات الإحصائيات ---
    @FXML private Label lblTotalItems;
    @FXML private Label lblTotalValue;
    @FXML private Label lblLowStock;
    @FXML private Label lblQueueCount;

    // --- جدول المنتجات والبحث ---
    @FXML private TextField txtSearch;
    @FXML private TableView<Item> itemTable;
    @FXML private TableColumn<Item, String> colItemId;
    @FXML private TableColumn<Item, String> colName;
    @FXML private TableColumn<Item, String> colCategory;
    @FXML private TableColumn<Item, Double> colPrice;
    @FXML private TableColumn<Item, Integer> colQuantity;
    @FXML private TableColumn<Item, Integer> colReorder;

    // --- حقول إضافة/تعديل منتج ---
    @FXML private TextField txtSku;
    @FXML private TextField txtName;
    @FXML private TextField txtCategory;
    @FXML private TextField txtPrice;
    @FXML private TextField txtQty;
    @FXML private TextField txtReorder;

    // --- قسم طابور الطلبات ---
    @FXML private TextField txtCustomerName;
    @FXML private TextField txtOrderSku;
    @FXML private TextField txtOrderQty;
    @FXML private Label lblDraftSummary;
    @FXML private ListView<Order> queueListView;

    // --- قسم التقارير والحالة ---
    @FXML private TextArea txtReportArea;
    @FXML private Label lblStatus;

    private DatabaseManager dbManager;
    private InventoryManager inventoryManager;
    private ReportGenerator reportGenerator;

    private final ObservableList<Item> tableItems = FXCollections.observableArrayList();
    private final ObservableList<Order> queuedOrders = FXCollections.observableArrayList();
    private final List<OrderLine> draftLines = new ArrayList<>();
    private final List<SaleRecord> completedSales = new ArrayList<>();

    @FXML
    public void initialize() {
        dbManager = new DatabaseManager();
        dbManager.connect();
        inventoryManager = new InventoryManager(dbManager);
        reportGenerator = new ReportGenerator(inventoryManager, completedSales);

        colItemId.setCellValueFactory(new PropertyValueFactory<>("itemId"));
        colName.setCellValueFactory(new PropertyValueFactory<>("name"));
        colCategory.setCellValueFactory(new PropertyValueFactory<>("category"));
        colPrice.setCellValueFactory(new PropertyValueFactory<>("price"));
        colQuantity.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        colReorder.setCellValueFactory(new PropertyValueFactory<>("reorderLevel"));

        itemTable.setItems(tableItems);
        queueListView.setItems(queuedOrders);

        // تعبئة الحقول تلقائياً عند اختيار صف من الجدول
        itemTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            if (selected != null) {
                txtSku.setText(selected.getItemId());
                txtName.setText(selected.getName());
                txtCategory.setText(selected.getCategory());
                txtPrice.setText(String.valueOf(selected.getPrice()));
                txtQty.setText(String.valueOf(selected.getQuantity()));
                txtReorder.setText(String.valueOf(selected.getReorderLevel()));
                txtOrderSku.setText(selected.getItemId());
            }
        });

        refreshAllViews();
        setStatus("Connected and loaded inventory from MySQL.");
    }

    @FXML
    private void handleReloadDB() {
        inventoryManager.loadFromDB();
        refreshAllViews();
        setStatus("Reloaded items from database.");
    }

    @FXML
    private void handleSearch() {
        String query = txtSearch.getText();
        tableItems.setAll(inventoryManager.searchByName(query));
        setStatus("Showing search results for: \"" + query.trim() + "\"");
    }

    @FXML
    private void handleFilterLowStock() {
        tableItems.setAll(inventoryManager.getLowStockItems());
        setStatus("Showing low stock items only.");
    }

    @FXML
    private void handleShowAll() {
        txtSearch.clear();
        tableItems.setAll(inventoryManager.getAllItems());
        setStatus("Showing all items.");
    }

    @FXML
    private void handleSaveItem() {
        try {
            String sku = txtSku.getText().trim();
            String name = txtName.getText().trim();
            String category = txtCategory.getText().trim().isEmpty() ? "General" : txtCategory.getText().trim();
            double price = Double.parseDouble(txtPrice.getText().trim());
            int qty = Integer.parseInt(txtQty.getText().trim());
            int reorder = Integer.parseInt(txtReorder.getText().trim());

            if (sku.isEmpty() || name.isEmpty() || price <= 0 || qty < 0 || reorder < 0) {
                setStatus("Please enter valid item details (positive price, non-negative quantity and reorder level).");
                return;
            }

            Item item = new Item(sku, name, category, price, qty, reorder);
            boolean ok = inventoryManager.addItem(item);
            if (ok) {
                refreshAllViews();
                clearItemFields();
                setStatus("Saved item " + sku + " successfully.");
            } else {
                setStatus("Failed to save item.");
            }
        } catch (NumberFormatException e) {
            setStatus("Invalid number in Price, Quantity, or Reorder Level.");
        }
    }

    @FXML
    private void handleUpdateStock() {
        try {
            String sku = txtSku.getText().trim();
            int newQty = Integer.parseInt(txtQty.getText().trim());
            if (sku.isEmpty() || newQty < 0) {
                setStatus("Enter a valid SKU and non-negative quantity.");
                return;
            }
            if (inventoryManager.getItem(sku) == null) {
                setStatus("Item with SKU " + sku + " not found.");
                return;
            }
            inventoryManager.updateStock(sku, newQty);
            refreshAllViews();
            setStatus("Updated stock for " + sku + " to " + newQty + ".");
        } catch (NumberFormatException e) {
            setStatus("Invalid quantity value.");
        }
    }

    @FXML
    private void handleDeleteItem() {
        Item selected = itemTable.getSelectionModel().getSelectedItem();
        String sku = (selected != null) ? selected.getItemId() : txtSku.getText().trim();

        if (sku.isEmpty()) {
            setStatus("Select an item from the table or enter its SKU to delete.");
            return;
        }

        boolean removed = inventoryManager.removeItem(sku);
        if (removed) {
            refreshAllViews();
            clearItemFields();
            setStatus("Deleted item " + sku + ".");
        } else {
            setStatus("Item " + sku + " not found.");
        }
    }

    @FXML
    private void handleAddOrderLine() {
        try {
            String sku = txtOrderSku.getText().trim();
            int qty = Integer.parseInt(txtOrderQty.getText().trim());

            Item item = inventoryManager.getItem(sku);
            if (item == null) {
                setStatus("Item SKU \"" + sku + "\" not found in inventory.");
                return;
            }
            if (qty <= 0) {
                setStatus("Order quantity must be greater than 0.");
                return;
            }

            draftLines.add(new OrderLine(item.getItemId(), qty, item.getPrice()));
            txtOrderSku.clear();
            txtOrderQty.clear();
            updateDraftSummary();
            setStatus("Added line: " + item.getItemId() + " x" + qty);
        } catch (NumberFormatException e) {
            setStatus("Please enter a valid numeric order quantity.");
        }
    }

    @FXML
    private void handlePlaceOrder() {
        String customer = txtCustomerName.getText().trim();
        if (customer.isEmpty()) {
            customer = "Walk-in Customer";
        }
        if (draftLines.isEmpty()) {
            setStatus("Add at least one order line before placing an order.");
            return;
        }

        Order order = new Order(0, customer, new Date(), OrderStatus.PENDING);
        for (OrderLine line : draftLines) {
            order.addLine(line);
        }

        inventoryManager.placeOrder(order);
        draftLines.clear();
        txtCustomerName.clear();
        updateDraftSummary();
        refreshAllViews();
        setStatus("Order placed in FIFO queue for " + customer + ".");
    }

    @FXML
    private void handleClearDraft() {
        draftLines.clear();
        updateDraftSummary();
        setStatus("Cleared current order draft.");
    }

    @FXML
    private void handlePeekOrder() {
        Order next = inventoryManager.getOrderQueue().peek();
        if (next == null) {
            setStatus("Order queue is empty.");
        } else {
            setStatus("Next in queue -> " + next);
        }
    }

    @FXML
    private void handleProcessNextOrder() {
        Order preview = inventoryManager.getOrderQueue().peek();
        if (preview == null) {
            setStatus("No orders in the queue to process.");
            return;
        }

        SaleRecord sale = inventoryManager.processNextOrder();
        refreshAllViews();

        if (sale != null) {
            completedSales.add(sale);
            setStatus(String.format(Locale.US, "Completed Order #%d | Sale Total: $%.2f",
                    sale.getOrderId(), sale.getTotal()));
        } else {
            setStatus("Order #" + preview.getOrderId() + " could not be completed (insufficient stock).");
        }
    }

    @FXML
    private void handleStockReport() {
        txtReportArea.setText(reportGenerator.stockReport());
        setStatus("Generated Stock Report.");
    }

    @FXML
    private void handleLowStockReport() {
        txtReportArea.setText(reportGenerator.lowStockReport());
        setStatus("Generated Low Stock Report.");
    }

    @FXML
    private void handleSalesReport() {
        txtReportArea.setText(reportGenerator.salesReport(null, null));
        setStatus("Generated Sales Report.");
    }

    @FXML
    private void handleExportCSV() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Export Inventory to CSV");
        fileChooser.setInitialFileName("inventory_report.csv");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"));

        File file = fileChooser.showSaveDialog(itemTable.getScene().getWindow());
        if (file != null) {
            String result = reportGenerator.exportToCSV(file.getAbsolutePath());
            setStatus(result);
        }
    }

    private void refreshAllViews() {
        List<Item> allItems = inventoryManager.getAllItems();
        tableItems.setAll(allItems);
        queuedOrders.setAll(inventoryManager.getOrderQueue().getAll());

        double totalValue = 0.0;
        for (Item item : allItems) {
            totalValue += item.getTotalValue();
        }

        lblTotalItems.setText(String.valueOf(allItems.size()));
        lblTotalValue.setText(String.format(Locale.US, "$%.2f", totalValue));
        lblLowStock.setText(String.valueOf(inventoryManager.getLowStockItems().size()));
        lblQueueCount.setText(String.valueOf(inventoryManager.getOrderQueue().size()));
    }

    private void updateDraftSummary() {
        double total = 0.0;
        for (OrderLine line : draftLines) {
            total += line.getSubtotal();
        }
        lblDraftSummary.setText(String.format(Locale.US, "Draft Lines: %d | Total: $%.2f",
                draftLines.size(), total));
    }

    private void clearItemFields() {
        txtSku.clear();
        txtName.clear();
        txtCategory.clear();
        txtPrice.clear();
        txtQty.clear();
        txtReorder.clear();
        itemTable.getSelectionModel().clearSelection();
    }

    private void setStatus(String message) {
        lblStatus.setText(message);
    }

    public void shutdown() {
        if (dbManager != null) {
            dbManager.close();
        }
    }
}