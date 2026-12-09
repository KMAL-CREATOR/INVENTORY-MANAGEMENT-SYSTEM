package org.example.demo3;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.URL;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OwnerController {

    private enum Section { DASHBOARD, INVENTORY, ORDERS, REPORTS }

    private static final Pattern KPI_REVENUE =
            Pattern.compile("Revenue:\\s*\\$?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern KPI_PENDING =
            Pattern.compile("Pending:\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

    @FXML private BorderPane rootPane;
    @FXML private Button btnNavDashboard;
    @FXML private Button btnNavInventory;
    @FXML private Button btnNavOrders;
    @FXML private Button btnNavReports;

    @FXML private Label lblKpiTotalItems;
    @FXML private Label lblKpiLowStock;
    @FXML private Label lblKpiPending;
    @FXML private Label lblKpiRevenue;

    @FXML private HBox midRow;
    @FXML private VBox rightCol;
    @FXML private HBox botRow;
    @FXML private VBox cardStock;
    @FXML private VBox cardSales;
    @FXML private VBox cardQueue;
    @FXML private HBox queueBox;
    @FXML private Label lblQueueCount;
    @FXML private TextArea txtQueueLog;
    @FXML private ListView<Order> processingList;
    @FXML private VBox cardUpdate;
    @FXML private VBox cardReports;
    @FXML private VBox cardLow;

    @FXML private TextField txtSearch;
    @FXML private CheckBox chkLowStockOnly;
    @FXML private Label lblStockCount;
    @FXML private TableView<Item> inventoryTable;
    @FXML private TableColumn<Item, String> colSku;
    @FXML private TableColumn<Item, String> colName;
    @FXML private TableColumn<Item, String> colCategory;
    @FXML private TableColumn<Item, Double> colPrice;
    @FXML private TableColumn<Item, Integer> colQty;
    @FXML private TableColumn<Item, Integer> colReorder;
    @FXML private TableColumn<Item, String> colStatus;

    @FXML private HBox topSellersBox;
    @FXML private TextField txtInvoiceFilter;
    @FXML private ListView<String> invoicesListView;
    @FXML private TextArea txtInvoiceDetails;

    @FXML private TextField txtStockSku;
    @FXML private TextField txtStockChange;

    @FXML private BarChart<String, Number> stockChart;
    @FXML private TableView<Item> lowTable;
    @FXML private TableColumn<Item, String> colLowName;
    @FXML private TableColumn<Item, Integer> colLowQty;
    @FXML private TableColumn<Item, Integer> colLowMin;

    @FXML private HBox statusBar;
    @FXML private Label lblStatusIcon;
    @FXML private Label lblStatus;

    private InventoryApp app;
    private InventoryManager inventoryManager;
    private DatabaseManager dbManager;
    private User currentUser;

    private final ObservableList<Item> inventoryRows = FXCollections.observableArrayList();
    private final ObservableList<Item> lowRows = FXCollections.observableArrayList();
    private final ObservableList<String> invoiceRows = FXCollections.observableArrayList();

    public void setAppContext(InventoryApp app, InventoryManager inventoryManager, DatabaseManager dbManager, User currentUser) {
        this.app = app;
        this.inventoryManager = inventoryManager;
        this.dbManager = dbManager;
        this.currentUser = currentUser;

        if (inventoryManager != null) {
            inventoryManager.loadFromDB();
        }

        refreshInventoryTable();
        refreshAnalyticsAndInvoices();
        setStatus("Owner dashboard ready (" + (currentUser != null ? currentUser.getFullName() : "OWNER") + ").");
    }

    @FXML
    public void initialize() {
        URL ownerCss = getClass().getResource("/org/example/demo3/owner.css");
        if (ownerCss == null) {
            ownerCss = OwnerController.class.getResource("owner.css");
        }
        if (ownerCss != null) {
            rootPane.getStylesheets().add(ownerCss.toExternalForm());
        }

        colSku.setCellValueFactory(new PropertyValueFactory<>("itemId"));
        colName.setCellValueFactory(new PropertyValueFactory<>("name"));
        colCategory.setCellValueFactory(new PropertyValueFactory<>("category"));
        colPrice.setCellValueFactory(new PropertyValueFactory<>("price"));
        colQty.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        colReorder.setCellValueFactory(new PropertyValueFactory<>("reorderLevel"));
        colStatus.setCellValueFactory(cd ->
                new SimpleStringProperty(cd.getValue().isLowStock() ? "Low stock" : "In stock"));

        colPrice.setCellFactory(col -> new TableCell<Item, Double>() {
            @Override
            protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : String.format(Locale.US, "$ %.2f", value));
            }
        });

        colStatus.setCellFactory(col -> new TableCell<Item, String>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label pill = new Label(value);
                pill.getStyleClass().addAll("o-pill", "Low stock".equals(value) ? "o-pill-low" : "o-pill-ok");
                setText(null);
                setGraphic(pill);
            }
        });

        inventoryTable.setRowFactory(tv -> new TableRow<Item>() {
            @Override
            protected void updateItem(Item item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("low-row");
                if (!empty && item != null && item.isLowStock()) {
                    getStyleClass().add("low-row");
                }
            }
        });

        inventoryTable.setItems(inventoryRows);
        inventoryTable.setPlaceholder(new Label("No items match your filter."));

        inventoryTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            if (selected != null) {
                txtStockSku.setText(selected.getItemId());
            }
        });

        colLowName.setCellValueFactory(new PropertyValueFactory<>("name"));
        colLowQty.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        colLowMin.setCellValueFactory(new PropertyValueFactory<>("reorderLevel"));
        lowTable.setItems(lowRows);
        lowTable.setPlaceholder(new Label("All products are above their reorder level."));

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> refreshInventoryTable());

        invoicesListView.setItems(invoiceRows);
        invoicesListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            if (selected != null && dbManager != null) {
                int orderId = extractInvoiceId(selected);
                txtInvoiceDetails.setText(orderId > 0 ? dbManager.buildInvoiceDetails(orderId) : "");
            }
        });
        txtInvoiceFilter.textProperty().addListener((obs, oldVal, newVal) -> refreshInvoices());

        processingList.setCellFactory(lv -> new ListCell<Order>() {
            @Override
            protected void updateItem(Order order, boolean empty) {
                super.updateItem(order, empty);
                if (empty || order == null) {
                    setText(null);
                    return;
                }
                int units = 0;
                for (OrderLine line : order.getLines()) {
                    units += line.getQuantity();
                }
                setText("#" + order.getOrderId() + " · " + order.getCustomerName() + " · "
                        + units + (units == 1 ? " item" : " items") + " · "
                        + String.format(Locale.US, "$%,.2f", order.getTotalAmount()));
            }
        });
        processingList.setPlaceholder(new Label("No accepted orders in progress."));

        Timeline poll = new Timeline(new KeyFrame(Duration.seconds(5), e -> {
            if (cardQueue.isVisible()) {
                refreshQueueFromDB();
            }
        }));
        poll.setCycleCount(Timeline.INDEFINITE);
        poll.play();
        rootPane.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                poll.stop();
            }
        });

        showSection(Section.DASHBOARD);
    }

    private void showSection(Section section) {
        boolean dash = section == Section.DASHBOARD;
        boolean stock = dash || section == Section.INVENTORY;
        boolean sales = dash || section == Section.ORDERS;
        boolean update = dash || section == Section.INVENTORY;
        boolean reports = dash || section == Section.REPORTS;
        boolean low = dash || section == Section.INVENTORY || section == Section.REPORTS;

        setShown(cardStock, stock);
        setShown(cardSales, sales);
        setShown(cardQueue, sales);
        setShown(cardUpdate, update);
        setShown(rightCol, sales || update);
        setShown(midRow, stock || sales || update);
        setShown(cardReports, reports);
        setShown(cardLow, low);
        setShown(botRow, reports || low);

        for (Button b : List.of(btnNavDashboard, btnNavInventory, btnNavOrders, btnNavReports)) {
            b.getStyleClass().remove("nav-tab-active");
        }
        switch (section) {
            case DASHBOARD -> btnNavDashboard.getStyleClass().add("nav-tab-active");
            case INVENTORY -> btnNavInventory.getStyleClass().add("nav-tab-active");
            case ORDERS -> btnNavOrders.getStyleClass().add("nav-tab-active");
            case REPORTS -> btnNavReports.getStyleClass().add("nav-tab-active");
        }
    }

    private void setShown(Node node, boolean show) {
        node.setVisible(show);
        node.setManaged(show);
    }

    @FXML private void handleNavDashboard() { showSection(Section.DASHBOARD); }
    @FXML private void handleNavInventory() { showSection(Section.INVENTORY); }
    @FXML private void handleNavOrders() { showSection(Section.ORDERS); }
    @FXML private void handleNavReports() { showSection(Section.REPORTS); }

    @FXML
    private void handleRefreshAll() {
        if (inventoryManager != null) {
            inventoryManager.loadFromDB();
        }
        refreshInventoryTable();
        refreshAnalyticsAndInvoices();
        setStatus("Inventory, top-selling products, and invoices refreshed from database.");
    }

    @FXML
    private void handleSwitchRole() {
        if (app != null) {
            app.showLoginView();
        }
    }

    @FXML
    private void handleFilterChanged() {
        refreshInventoryTable();
    }

    @FXML
    private void handleAddItem() {
        saveItemFromDialog(null);
    }

    @FXML
    private void handleEditItem() {
        Item selected = inventoryTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            setStatus("Select an item from the table to edit.");
            return;
        }
        saveItemFromDialog(selected);
    }

    private void saveItemFromDialog(Item existing) {
        if (inventoryManager == null) {
            return;
        }
        Optional<Item> result = showItemDialog(existing);
        if (result.isEmpty()) {
            return;
        }
        Item item = result.get();
        boolean wasExisting = inventoryManager.getItem(item.getItemId()) != null;
        inventoryManager.addItem(item);

        refreshInventoryTable();
        refreshAnalyticsAndInvoices();
        setStatus((wasExisting ? "Updated item " : "Added new item ") + item.getItemId() + " (" + item.getName() + ").");
    }

    private Optional<Item> showItemDialog(Item existing) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "Add Item" : "Edit Item");
        dialog.setHeaderText(existing == null ? "Add a new product" : "Edit " + existing.getName());

        DialogPane pane = dialog.getDialogPane();
        attachOwnerCss(pane);

        ButtonType saveType = new ButtonType(existing == null ? "Add Item" : "Save Changes", ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        TextField fSku = new TextField(existing != null ? existing.getItemId() : "");
        TextField fName = new TextField(existing != null ? existing.getName() : "");
        TextField fCategory = new TextField(existing != null && existing.getCategory() != null ? existing.getCategory() : "");
        TextField fPrice = new TextField(existing != null ? String.format(Locale.US, "%.2f", existing.getPrice()) : "");
        TextField fQty = new TextField(existing != null ? String.valueOf(existing.getQuantity()) : "");
        TextField fReorder = new TextField(existing != null ? String.valueOf(existing.getReorderLevel()) : "5");
        for (TextField f : List.of(fSku, fName, fCategory, fPrice, fQty, fReorder)) {
            f.getStyleClass().add("o-input");
            f.setPrefWidth(220);
        }
        fSku.setPromptText("e.g. ELC-105");
        fName.setPromptText("Product name");
        fCategory.setPromptText("Electronics / Furniture...");
        fPrice.setPromptText("0.00");
        fQty.setPromptText("0");
        if (existing != null) {
            fSku.setDisable(true);
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        String[] labels = {"SKU", "Name", "Category", "Price ($)", "Quantity", "Reorder level"};
        TextField[] fields = {fSku, fName, fCategory, fPrice, fQty, fReorder};
        for (int i = 0; i < labels.length; i++) {
            Label l = new Label(labels[i]);
            l.getStyleClass().add("o-label");
            grid.add(l, 0, i);
            grid.add(fields[i], 1, i);
        }

        Label error = new Label();
        error.getStyleClass().add("form-error");
        VBox content = new VBox(12, grid, error);
        content.setPadding(new Insets(14, 8, 4, 8));
        pane.setContent(content);

        final Item[] built = new Item[1];
        Button saveBtn = (Button) pane.lookupButton(saveType);
        saveBtn.addEventFilter(ActionEvent.ACTION, ev -> {
            String sku = fSku.getText().trim();
            String name = fName.getText().trim();
            String category = fCategory.getText().trim().isEmpty() ? "General" : fCategory.getText().trim();
            if (sku.isEmpty() || name.isEmpty()) {
                error.setText("SKU and Product Name are required.");
                ev.consume();
                return;
            }
            double price;
            int qty;
            int reorder;
            try {
                price = Double.parseDouble(fPrice.getText().trim());
                qty = Integer.parseInt(fQty.getText().trim());
                reorder = fReorder.getText().trim().isEmpty() ? 5 : Integer.parseInt(fReorder.getText().trim());
            } catch (NumberFormatException e) {
                error.setText("Enter valid numbers for Price, Quantity, and Reorder Level.");
                ev.consume();
                return;
            }
            if (price < 0 || qty < 0 || reorder < 0) {
                error.setText("Values cannot be negative.");
                ev.consume();
                return;
            }
            built[0] = new Item(sku, name, category, price, qty, reorder);
        });

        Optional<ButtonType> choice = dialog.showAndWait();
        if (choice.isPresent() && choice.get() == saveType && built[0] != null) {
            return Optional.of(built[0]);
        }
        return Optional.empty();
    }

    @FXML
    private void handleDeleteItem() {
        if (inventoryManager == null) {
            return;
        }
        Item selected = inventoryTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            setStatus("Select an item from the table to delete.");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Delete Item");
        confirm.setHeaderText("Delete " + selected.getName() + " (" + selected.getItemId() + ")?");
        confirm.setContentText("This removes the product from the inventory.");
        attachOwnerCss(confirm.getDialogPane());
        Optional<ButtonType> answer = confirm.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }

        String sku = selected.getItemId();
        inventoryManager.removeItem(sku);
        inventoryTable.getSelectionModel().clearSelection();
        txtStockSku.clear();
        refreshInventoryTable();
        refreshAnalyticsAndInvoices();
        setStatus("Deleted item " + sku + ".");
    }

    @FXML
    private void handleApplyStockChange() {
        Integer change = parseChange();
        if (change == null) {
            return;
        }
        if (change == 0) {
            setStatus("Enter a change other than 0 (for example + 50 or - 5).");
            return;
        }
        applyStockDelta(change);
    }

    @FXML
    private void handleStockIn() {
        Integer change = parseChange();
        if (change == null) {
            return;
        }
        if (change == 0) {
            setStatus("Enter a quantity greater than 0.");
            return;
        }
        applyStockDelta(Math.abs(change));
    }

    @FXML
    private void handleStockOut() {
        Integer change = parseChange();
        if (change == null) {
            return;
        }
        if (change == 0) {
            setStatus("Enter a quantity greater than 0.");
            return;
        }
        applyStockDelta(-Math.abs(change));
    }

    private Integer parseChange() {
        try {
            return Integer.parseInt(txtStockChange.getText().replace(" ", "").trim());
        } catch (NumberFormatException e) {
            setStatus("Enter a valid whole number for Change (for example + 50).");
            return null;
        }
    }

    private void applyStockDelta(int delta) {
        if (inventoryManager == null) {
            return;
        }
        String sku = txtStockSku.getText().trim();
        if (sku.isEmpty()) {
            Item selected = inventoryTable.getSelectionModel().getSelectedItem();
            sku = (selected != null) ? selected.getItemId() : "";
        }
        if (sku.isEmpty()) {
            setStatus("Select an item or type an Item ID first.");
            return;
        }
        Item current = inventoryManager.getItem(sku);
        if (current == null) {
            setStatus("Item " + sku + " not found.");
            return;
        }
        int newQty = current.getQuantity() + delta;
        if (newQty < 0) {
            setStatus("Not enough stock: " + sku + " has only " + current.getQuantity() + " units.");
            return;
        }

        inventoryManager.updateStock(sku, newQty);
        txtStockChange.clear();
        refreshInventoryTable();
        refreshAnalyticsAndInvoices();
        setStatus((delta > 0 ? "Restocked +" : "Removed ") + Math.abs(delta) + " units for " + sku + " (now " + newQty + ").");
    }

    @FXML
    private void handleAcceptNextOrder() {
        if (inventoryManager == null) {
            return;
        }
        if (inventoryManager.getOrderQueue().peek() == null) {
            setStatus("The order queue is empty.");
            return;
        }

        Order accepted = inventoryManager.acceptNextOrder();
        if (accepted != null) {
            logQueue("Order #" + accepted.getOrderId() + " -> PROCESSING (stock deducted)");
            setStatus("Accepted order #" + accepted.getOrderId() + ". It is now in progress.");
        } else {
            Order stuck = inventoryManager.getOrderQueue().peek();
            if (stuck != null) {
                logQueue("Order #" + stuck.getOrderId() + " is waiting: not enough stock");
                setStatus("Order #" + stuck.getOrderId() + " cannot be accepted yet: not enough stock. It stays at the front of the queue.");
            } else {
                setStatus("The order queue is empty.");
            }
        }

        refreshInventoryTable();
        refreshAnalyticsAndInvoices();
    }

    @FXML
    private void handleRejectFrontOrder() {
        if (inventoryManager == null) {
            return;
        }
        Order front = inventoryManager.getOrderQueue().peek();
        if (front == null) {
            setStatus("The order queue is empty.");
            return;
        }

        TextInputDialog dialog = new TextInputDialog("Out of stock");
        dialog.setTitle("Reject Order");
        dialog.setHeaderText("Reject order #" + front.getOrderId() + " for " + front.getCustomerName() + "?");
        dialog.setContentText("Reason shown to the customer:");
        attachOwnerCss(dialog.getDialogPane());
        Optional<String> reason = dialog.showAndWait();
        if (reason.isEmpty()) {
            return;
        }
        String text = reason.get().trim().isEmpty() ? "Rejected by the store." : reason.get().trim();

        Order cancelled = inventoryManager.cancelNextOrder(text);
        if (cancelled != null) {
            logQueue("Order #" + cancelled.getOrderId() + " -> CANCELLED (" + text + ")");
            setStatus("Rejected order #" + cancelled.getOrderId() + ".");
        }
        refreshAnalyticsAndInvoices();
    }

    @FXML
    private void handleCompleteOrder() {
        if (inventoryManager == null) {
            return;
        }
        Order target = processingList.getSelectionModel().getSelectedItem();
        if (target == null && !processingList.getItems().isEmpty()) {
            target = processingList.getItems().get(0);
        }
        if (target == null) {
            setStatus("There are no accepted orders to complete.");
            return;
        }

        SaleRecord sale = inventoryManager.completeOrder(target.getOrderId());
        if (sale != null) {
            logQueue("Order #" + sale.getOrderId() + " -> COMPLETED ($" + String.format(Locale.US, "%.2f", sale.getTotal()) + ")");
            setStatus("Marked order #" + sale.getOrderId() + " as completed.");
        } else {
            setStatus("Could not complete order #" + target.getOrderId() + ".");
        }
        refreshAnalyticsAndInvoices();
    }

    @FXML
    private void handleReloadQueue() {
        refreshQueueFromDB();
        setStatus("Queue reloaded from the database (" + inventoryManager.getOrderQueue().size() + " waiting).");
    }

    private void refreshQueueFromDB() {
        if (inventoryManager == null) {
            return;
        }
        inventoryManager.reloadQueueFromDB();
        renderQueue();

        Order selected = processingList.getSelectionModel().getSelectedItem();
        processingList.getItems().setAll(inventoryManager.getProcessingOrders());
        if (selected != null) {
            for (Order row : processingList.getItems()) {
                if (row.getOrderId() == selected.getOrderId()) {
                    processingList.getSelectionModel().select(row);
                    break;
                }
            }
        }
    }

    private void renderQueue() {
        queueBox.getChildren().clear();
        List<Order> waiting = inventoryManager.getOrderQueue().getAll();
        lblQueueCount.setText(waiting.size() + " waiting");

        if (waiting.isEmpty()) {
            Label empty = new Label("No pending orders in the queue.");
            empty.getStyleClass().add("o-muted");
            queueBox.getChildren().add(empty);
            return;
        }

        int shown = Math.min(3, waiting.size());
        for (int i = 0; i < shown; i++) {
            Order order = waiting.get(i);
            int units = 0;
            for (OrderLine line : order.getLines()) {
                units += line.getQuantity();
            }
            String tag = (i == 0) ? "Front" : (i == waiting.size() - 1 ? "Rear" : "");

            Label rank = new Label("#" + order.getOrderId() + (tag.isEmpty() ? "" : "  " + tag));
            rank.getStyleClass().add("queue-rank");
            Label customer = new Label(order.getCustomerName());
            customer.getStyleClass().add("queue-text");
            Label summary = new Label(units + (units == 1 ? " item" : " items") + " · "
                    + String.format(Locale.US, "$%,.2f", order.calculateTotal()));
            summary.getStyleClass().add("queue-text");

            VBox card = new VBox(3, rank, customer, summary);
            card.getStyleClass().add(i == 0 ? "queue-card-front" : "queue-card");
            card.setPrefWidth(10);
            card.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(card, Priority.ALWAYS);

            if (i > 0) {
                Label arrow = new Label("←");
                arrow.getStyleClass().add("queue-arrow");
                queueBox.getChildren().add(arrow);
            }
            queueBox.getChildren().add(card);
        }

        if (waiting.size() > shown) {
            Label more = new Label("+" + (waiting.size() - shown) + " more");
            more.getStyleClass().add("o-muted");
            queueBox.getChildren().add(more);
        }
    }

    private void logQueue(String message) {
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        txtQueueLog.appendText("[" + time + "] " + message + "\n");
    }

    @FXML
    private void handleFilterInvoices() {
        refreshInvoices();
        setStatus("Filtered customer invoices.");
    }

    @FXML
    private void handleStockReport() {
        if (inventoryManager == null) {
            return;
        }
        StringBuilder sb = new StringBuilder("=== STOCK REPORT ===\n");
        double totalValue = 0.0;
        for (Item item : inventoryManager.getAllItems()) {
            double lineVal = item.getPrice() * item.getQuantity();
            totalValue += lineVal;
            sb.append(String.format(Locale.US, "%-10s | %-22s | %-12s | Qty: %3d | $%7.2f | Val: $%8.2f%n",
                    item.getItemId(), item.getName(), item.getCategory(),
                    item.getQuantity(), item.getPrice(), lineVal));
        }
        sb.append(String.format(Locale.US, "------------------------------------------------------------%nTotal Inventory Valuation: $%.2f%n", totalValue));
        showReportDialog("Stock Report", sb.toString());
        setStatus("Generated Stock Report.");
    }

    @FXML
    private void handleLowStockReport() {
        if (inventoryManager == null) {
            return;
        }
        StringBuilder sb = new StringBuilder("=== LOW STOCK REPORT ===\n");
        int count = 0;
        for (Item item : inventoryManager.getLowStockItems()) {
            count++;
            sb.append(String.format(Locale.US, "[LOW] %-10s | %-22s | Qty: %d (Reorder: %d)%n",
                    item.getItemId(), item.getName(), item.getQuantity(), item.getReorderLevel()));
        }
        if (count == 0) {
            sb.append("All products are above their reorder level.\n");
        }
        showReportDialog("Low Stock Report", sb.toString());
        setStatus("Generated Low Stock Report (" + count + " items).");
    }

    @FXML
    private void handleSalesReport() {
        if (dbManager == null) {
            return;
        }
        StringBuilder sb = new StringBuilder("=== TOP SELLING & STORE SUMMARY ===\n");
        sb.append(dbManager.getStoreQuickKpis()).append("\n\nTop Selling Products:\n");
        for (String line : dbManager.getTopSellingProductsSummary(10)) {
            sb.append("  ").append(line).append("\n");
        }
        showReportDialog("Sales Report", sb.toString());
        setStatus("Generated Sales & Top Selling Report.");
    }

    private void showReportDialog(String title, String text) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        dialog.setResizable(true);

        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.getStyleClass().add("receipt-area");
        area.setPrefSize(720, 420);

        DialogPane pane = dialog.getDialogPane();
        attachOwnerCss(pane);
        pane.setContent(area);
        pane.getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private void attachOwnerCss(DialogPane pane) {
        URL main = getClass().getResource("/org/example/demo3/style.css");
        if (main != null) {
            pane.getStylesheets().add(main.toExternalForm());
        }
        URL owner = getClass().getResource("/org/example/demo3/owner.css");
        if (owner != null) {
            pane.getStylesheets().add(owner.toExternalForm());
        }
    }

    @FXML
    private void handleExportCsv() {
        if (inventoryManager == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Inventory to CSV");
        chooser.setInitialFileName("inventory_report.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"));

        File file = chooser.showSaveDialog(inventoryTable.getScene().getWindow());
        if (file == null) {
            setStatus("CSV export cancelled.");
            return;
        }

        try (PrintWriter out = new PrintWriter(new FileWriter(file))) {
            out.println("SKU,Name,Category,Price,Quantity,ReorderLevel");
            for (Item item : inventoryManager.getAllItems()) {
                out.printf(Locale.US, "\"%s\",\"%s\",\"%s\",%.2f,%d,%d%n",
                        escapeCsv(item.getItemId()),
                        escapeCsv(item.getName()),
                        escapeCsv(item.getCategory()),
                        item.getPrice(),
                        item.getQuantity(),
                        item.getReorderLevel());
            }
            setStatus("Exported inventory CSV to " + file.getName());
        } catch (IOException e) {
            setStatus("Failed to export CSV: " + e.getMessage());
        }
    }

    private String escapeCsv(String val) {
        if (val == null) {
            return "";
        }
        return val.replace("\"", "\"\"");
    }

    private void refreshInventoryTable() {
        if (inventoryManager == null) {
            return;
        }
        String query = txtSearch.getText().trim().toLowerCase(Locale.ROOT);
        boolean lowOnly = chkLowStockOnly.isSelected();

        List<Item> filtered = new ArrayList<>();
        for (Item item : inventoryManager.getAllItems()) {
            String cat = (item.getCategory() != null) ? item.getCategory().toLowerCase(Locale.ROOT) : "";
            boolean matchesQuery = query.isEmpty()
                    || item.getItemId().toLowerCase(Locale.ROOT).contains(query)
                    || item.getName().toLowerCase(Locale.ROOT).contains(query)
                    || cat.contains(query);
            boolean matchesLow = !lowOnly || item.isLowStock();
            if (matchesQuery && matchesLow) {
                filtered.add(item);
            }
        }

        Item previouslySelected = inventoryTable.getSelectionModel().getSelectedItem();
        inventoryRows.setAll(filtered);
        if (previouslySelected != null) {
            for (Item row : inventoryRows) {
                if (row.getItemId().equalsIgnoreCase(previouslySelected.getItemId())) {
                    inventoryTable.getSelectionModel().select(row);
                    break;
                }
            }
        }
        inventoryTable.refresh();
        lblStockCount.setText(filtered.size() + (filtered.size() == 1 ? " item" : " items"));

        updateInventoryKpis();
        updateLowStockTable();
        updateStockChart();
    }

    private void updateInventoryKpis() {
        int total = 0;
        int low = 0;
        for (Item item : inventoryManager.getAllItems()) {
            total++;
            if (item.isLowStock()) {
                low++;
            }
        }
        lblKpiTotalItems.setText(String.valueOf(total));
        lblKpiLowStock.setText(String.valueOf(low));
    }

    private void updateLowStockTable() {
        List<Item> low = new ArrayList<>();
        for (Item item : inventoryManager.getLowStockItems()) {
            low.add(item);
        }
        lowRows.setAll(low);
    }

    private void updateStockChart() {
        List<Item> items = new ArrayList<>();
        for (Item item : inventoryManager.getAllItems()) {
            items.add(item);
        }
        items.sort(Comparator.comparingInt(Item::getQuantity));

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        Set<String> seen = new HashSet<>();
        int limit = Math.min(8, items.size());
        for (int i = 0; i < limit; i++) {
            Item item = items.get(i);
            String label = shorten(item.getName(), 12);
            if (!seen.add(label)) {
                label = label + " " + item.getItemId();
                seen.add(label);
            }
            XYChart.Data<String, Number> point = new XYChart.Data<>(label, item.getQuantity());
            if (item.isLowStock()) {
                point.nodeProperty().addListener((obs, oldNode, node) -> {
                    if (node != null) {
                        node.setStyle("-fx-bar-fill: #d64545;");
                    }
                });
            }
            series.getData().add(point);
        }
        stockChart.getData().clear();
        stockChart.getData().add(series);
    }

    private String shorten(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    private void refreshAnalyticsAndInvoices() {
        if (dbManager == null) {
            return;
        }
        refreshQueueFromDB();
        updateSalesKpis();
        renderTopSellers(dbManager.getTopSellingProductsSummary(5));
        refreshInvoices();
    }

    private void updateSalesKpis() {
        String kpis = dbManager.getStoreQuickKpis();
        String revenue = "—";
        String pending = "—";
        if (kpis != null) {
            Matcher mr = KPI_REVENUE.matcher(kpis);
            if (mr.find()) {
                try {
                    revenue = String.format(Locale.US, "$ %,.2f", Double.parseDouble(mr.group(1).replace(",", "")));
                } catch (NumberFormatException ignored) {
                }
            }
            Matcher mp = KPI_PENDING.matcher(kpis);
            if (mp.find()) {
                pending = mp.group(1);
            }
        }
        lblKpiRevenue.setText(revenue);
        lblKpiPending.setText(pending);
    }

    private void renderTopSellers(List<String> top) {
        topSellersBox.getChildren().clear();
        if (top == null || top.isEmpty()) {
            Label empty = new Label("No completed sales yet.");
            empty.getStyleClass().add("o-muted");
            topSellersBox.getChildren().add(empty);
            return;
        }
        int count = Math.min(3, top.size());
        for (int i = 0; i < count; i++) {
            Label rank = new Label("TOP " + (i + 1));
            rank.getStyleClass().add("queue-rank");
            Label text = new Label(top.get(i));
            text.setWrapText(true);
            text.getStyleClass().add("queue-text");

            VBox card = new VBox(4, rank, text);
            card.getStyleClass().add(i == 0 ? "queue-card-front" : "queue-card");
            card.setPrefWidth(10);
            HBox.setHgrow(card, Priority.ALWAYS);
            card.setMaxWidth(Double.MAX_VALUE);
            topSellersBox.getChildren().add(card);
        }
    }

    private void refreshInvoices() {
        if (dbManager == null) {
            return;
        }
        String filter = txtInvoiceFilter.getText();
        List<String> list = dbManager.getCustomerInvoicesList(filter);
        if (list.isEmpty()) {
            invoiceRows.setAll("No invoices found.");
            txtInvoiceDetails.setText("No invoice selected.");
        } else {
            invoiceRows.setAll(list);
            invoicesListView.getSelectionModel().selectFirst();
        }
    }

    private int extractInvoiceId(String row) {
        try {
            int hashIdx = row.indexOf('#');
            int pipeIdx = row.indexOf('|', hashIdx);
            if (hashIdx >= 0 && pipeIdx > hashIdx) {
                return Integer.parseInt(row.substring(hashIdx + 1, pipeIdx).trim());
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    private void setStatus(String message) {
        lblStatus.setText(message);
        String m = (message == null) ? "" : message.toLowerCase(Locale.ROOT);

        String level;
        String icon;
        if (m.contains("required") || m.contains("cannot") || m.startsWith("enter") || m.startsWith("select")
                || m.contains("not found") || m.contains("not enough") || m.startsWith("failed") || m.startsWith("could not")
                || m.contains("must be") || m.contains("valid")) {
            level = "bar-error";
            icon = "!";
        } else if (m.startsWith("added") || m.startsWith("updated") || m.startsWith("deleted")
                || m.startsWith("restocked") || m.startsWith("removed") || m.startsWith("generated")
                || m.startsWith("exported") || m.contains("refreshed") || m.startsWith("filtered")
                || m.startsWith("completed") || m.startsWith("cancelled") || m.contains("reloaded")
                || m.startsWith("accepted") || m.startsWith("rejected") || m.startsWith("marked")) {
            level = "bar-success";
            icon = "✓";
        } else {
            level = "bar-info";
            icon = "i";
        }

        statusBar.getStyleClass().removeAll("bar-success", "bar-error", "bar-info");
        statusBar.getStyleClass().add(level);
        lblStatusIcon.setText(icon);
    }
}
