package org.example.demo3;

import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import java.net.URL;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.prefs.Preferences;

public class CustomerController {

    private static final String ALL_CATEGORIES = "All Categories";
    private static final int LOW_STOCK_THRESHOLD = 5;

    @FXML private FlowPane categoryChipsPane;
    @FXML private TextField txtSearch;
    @FXML private CheckBox chkInStockOnly;
    @FXML private ScrollPane catalogScrollPane;
    @FXML private TilePane productsTilePane;

    @FXML private Label lblOrderStatus;
    @FXML private TextField txtCustomerName;
    @FXML private ListView<OrderLine> cartListView;
    @FXML private Label lblCartSummary;
    @FXML private Label lblCartTotal;
    @FXML private TabPane ordersTabPane;
    @FXML private Tab receiptTab;
    @FXML private VBox ordersBox;
    @FXML private TextArea txtReceiptArea;
    @FXML private Label lblStatus;
    @FXML private Label lblStatusIcon;
    @FXML private HBox statusBar;
    @FXML private Label lblAvatar;
    @FXML private Label lblHeaderName;
    private Label lblCartBadge;
    @FXML private BorderPane rootPane;
    @FXML private Button btnTheme;
    @FXML private Button btnCart;
    @FXML private Button btnReport;
    @FXML private SplitPane mainSplit;
    @FXML private VBox sidePanel;
    @FXML private VBox cartPane;
    @FXML private VBox reportPane;
    @FXML private Label lblStatOrders;
    @FXML private Label lblStatSpent;
    @FXML private Label lblStatPending;

    private InventoryApp app;
    private InventoryManager inventoryManager;
    private DatabaseManager dbManager;
    private User currentUser;

    private Timeline pollTimeline;
    private String lastOrdersSignature = "";
    private final List<OrderLine> orderLines = new ArrayList<>();
    private Order currentOrder;
    private String selectedSku = "";
    private String selectedCategory = ALL_CATEGORIES;

    private enum PanelMode { NONE, CART, REPORT }

    private PanelMode panelMode = PanelMode.NONE;
    private final Preferences prefs = Preferences.userNodeForPackage(CustomerController.class);
    private boolean darkMode;

    private record CategoryTheme(String bgHex, String textHex, String borderHex, String activeBgHex) {}

    public void setAppContext(InventoryApp app, InventoryManager inventoryManager, DatabaseManager dbManager, User currentUser) {
        this.app = app;
        this.inventoryManager = inventoryManager;
        this.dbManager = dbManager;
        this.currentUser = currentUser;

        if (currentUser != null && txtCustomerName != null && txtCustomerName.getText().isBlank()) {
            txtCustomerName.setText(currentUser.getFullName());
        }

        updateHeaderUser();
        populateCategories();
        refreshCatalog();
        refreshPurchases();
        updateOrderUI();
        setStatus("Welcome, " + (currentUser != null ? currentUser.getFullName() : "Customer") + ".");
    }

    private void applyTheme() {
        URL darkUrl = getClass().getResource("/org/example/demo3/dark.css");
        if (darkUrl == null) {
            darkUrl = CustomerController.class.getResource("dark.css");
        }
        if (darkUrl != null) {
            String ext = darkUrl.toExternalForm();
            if (!rootPane.getStylesheets().contains(ext)) {
                rootPane.getStylesheets().add(ext);
            }
        }
        rootPane.getStyleClass().remove("dark");
        if (darkMode) {
            rootPane.getStyleClass().add("dark");
        }
        btnTheme.setText(darkMode ? "☀" : "☾");
    }

    @FXML
    private void handleToggleTheme() {
        darkMode = !darkMode;
        prefs.putBoolean("darkMode", darkMode);
        applyTheme();
        setStatus(darkMode ? "Dark mode on." : "Light mode on.");
    }

    private void showPanel(PanelMode mode) {
        panelMode = mode;
        boolean open = mode != PanelMode.NONE;
        boolean inSplit = mainSplit.getItems().contains(sidePanel);

        if (open && !inSplit) {
            mainSplit.getItems().add(sidePanel);
            Platform.runLater(() -> mainSplit.setDividerPositions(0.64));
        } else if (!open && inSplit) {
            mainSplit.getItems().remove(sidePanel);
        }

        cartPane.setVisible(mode == PanelMode.CART);
        cartPane.setManaged(mode == PanelMode.CART);
        reportPane.setVisible(mode == PanelMode.REPORT);
        reportPane.setManaged(mode == PanelMode.REPORT);

        btnCart.getStyleClass().remove("btn-header-active");
        btnReport.getStyleClass().remove("btn-header-active");
        if (mode == PanelMode.CART) {
            btnCart.getStyleClass().add("btn-header-active");
        } else if (mode == PanelMode.REPORT) {
            btnReport.getStyleClass().add("btn-header-active");
        }
    }

    @FXML
    private void handleToggleCart() {
        showPanel(panelMode == PanelMode.CART ? PanelMode.NONE : PanelMode.CART);
    }

    @FXML
    private void handleToggleReport() {
        if (panelMode == PanelMode.REPORT) {
            showPanel(PanelMode.NONE);
            return;
        }
        refreshPurchases();
        showPanel(PanelMode.REPORT);
    }

    private void updateReportStats(List<Order> orders) {
        int total = orders.size();
        int active = 0;
        double spent = 0.0;
        for (Order order : orders) {
            if (order.getStatus() == OrderStatus.PENDING || order.getStatus() == OrderStatus.PROCESSING) {
                active++;
            }
            if (order.getStatus() == OrderStatus.COMPLETED) {
                spent += order.getTotalAmount();
            }
        }
        lblStatOrders.setText(String.valueOf(total));
        lblStatSpent.setText(String.format(Locale.US, "$%,.2f", spent));
        lblStatPending.setText(String.valueOf(active));
    }

    private void updateHeaderUser() {
        String full = (currentUser != null && currentUser.getFullName() != null) ? currentUser.getFullName().trim() : "";
        if (lblHeaderName != null) {
            lblHeaderName.setText(full.isEmpty() ? "Customer" : full);
        }
        if (lblAvatar != null) {
            lblAvatar.setText(initialsOf(full));
        }
    }

    private String initialsOf(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        String[] parts = name.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String second = parts.length > 1
                ? parts[1].substring(0, 1)
                : (parts[0].length() > 1 ? parts[0].substring(1, 2) : "");
        return (first + second).toUpperCase(Locale.ROOT);
    }

    @FXML
    public void initialize() {
        URL customerCss = getClass().getResource("/org/example/demo3/customer.css");
        if (customerCss == null) {
            customerCss = CustomerController.class.getResource("customer.css");
        }
        if (customerCss != null) {
            rootPane.getStylesheets().add(customerCss.toExternalForm());
        }

        lblCartBadge = new Label("0");
        lblCartBadge.getStyleClass().add("cart-pill-badge");
        btnCart.setContentDisplay(ContentDisplay.RIGHT);
        btnCart.setGraphicTextGap(8);
        darkMode = prefs.getBoolean("darkMode", false);
        applyTheme();
        SplitPane.setResizableWithParent(sidePanel, false);
        mainSplit.getItems().remove(sidePanel);
        showPanel(PanelMode.NONE);

        cartListView.setCellFactory(lv -> new CartCell());
        cartListView.setFocusTraversable(false);
        Label emptyCart = new Label("Your cart is empty.\nAdd items from the catalog.");
        emptyCart.getStyleClass().add("muted-text");
        emptyCart.setAlignment(Pos.CENTER);
        emptyCart.setWrapText(true);
        cartListView.setPlaceholder(emptyCart);

        if (txtSearch != null) {
            txtSearch.textProperty().addListener((obs, oldVal, newVal) -> refreshCatalog());
        }

        pollTimeline = new Timeline(new KeyFrame(Duration.seconds(5), e -> {
            if (panelMode == PanelMode.REPORT) {
                refreshPurchases();
            }
        }));
        pollTimeline.setCycleCount(Timeline.INDEFINITE);
        pollTimeline.play();
        mainSplit.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                pollTimeline.stop();
            }
        });
    }

    private class CartCell extends ListCell<OrderLine> {
        @Override
        protected void updateItem(OrderLine line, boolean empty) {
            super.updateItem(line, empty);
            if (empty || line == null) {
                setText(null);
                setGraphic(null);
                return;
            }

            Item item = (inventoryManager != null) ? inventoryManager.getItem(line.getItemId()) : null;
            String name = (item != null) ? item.getName() : line.getItemId();
            int available = (item != null) ? item.getQuantity() : 0;

            Label nameLbl = new Label(name);
            nameLbl.getStyleClass().add("cart-item-name");
            VBox info = new VBox(1, nameLbl);
            if (available < line.getQuantity()) {
                Label warn = new Label("Only " + available + " in stock");
                warn.getStyleClass().add("cart-warning");
                info.getChildren().add(warn);
            }
            HBox.setHgrow(info, Priority.ALWAYS);

            Button minus = new Button("−");
            minus.getStyleClass().add("stepper-btn");
            minus.setFocusTraversable(false);
            minus.setOnAction(e -> changeLineQuantity(line.getItemId(), -1));

            Label qty = new Label(String.valueOf(line.getQuantity()));
            qty.getStyleClass().add("cart-qty");

            Button plus = new Button("+");
            plus.getStyleClass().add("stepper-btn");
            plus.setFocusTraversable(false);
            plus.setOnAction(e -> changeLineQuantity(line.getItemId(), 1));

            Label sub = new Label(String.format(Locale.US, "$%,.2f", line.getSubtotal()));
            sub.getStyleClass().add("cart-subtotal");

            HBox row = new HBox(8, info, minus, qty, plus, sub);
            row.setAlignment(Pos.CENTER_LEFT);
            setText(null);
            setGraphic(row);
        }
    }

    private void loadPendingOrderIntoCart(int orderId) {
        if (dbManager == null) {
            return;
        }
        Order pendingOrder = dbManager.loadOrderById(orderId);
        if (pendingOrder == null || pendingOrder.getStatus() != OrderStatus.PENDING) {
            setStatus("This order is no longer pending, so it cannot be edited.");
            refreshPurchases();
            return;
        }

        orderLines.clear();
        for (OrderLine line : pendingOrder.getLines()) {
            Item item = (inventoryManager != null) ? inventoryManager.getItem(line.getItemId()) : null;
            double unitPrice = (item != null) ? item.getPrice() : line.getUnitPrice();
            orderLines.add(new OrderLine(line.getItemId(), line.getQuantity(), unitPrice));
        }

        currentOrder = pendingOrder;
        if (txtCustomerName != null && pendingOrder.getCustomerName() != null && !pendingOrder.getCustomerName().isBlank()) {
            txtCustomerName.setText(pendingOrder.getCustomerName());
        }

        updateOrderUI();
        showPanel(PanelMode.CART);
        setStatus("Loaded Pending Order #" + orderId + " into cart. Click 'Place Order' to resubmit it.");
    }

    private String categoryClass(String category) {
        String c = (category != null) ? category.trim().toLowerCase(Locale.ROOT) : "";
        if (c.contains("elect")) {
            return "cat-elect";
        }
        if (c.contains("perf")) {
            return "cat-perf";
        }
        if (c.contains("furn")) {
            return "cat-furn";
        }
        if (c.contains("make")) {
            return "cat-make";
        }
        return "cat-other";
    }

    private CategoryTheme themeForCategory(String category) {
        String c = (category != null) ? category.trim().toLowerCase(Locale.ROOT) : "";
        if (ALL_CATEGORIES.equalsIgnoreCase(category)) {
            return new CategoryTheme("#eff6ff", "#1d4ed8", "#bfdbfe", "#2563eb");
        }
        if (c.contains("elect")) {
            return new CategoryTheme("#e0f2fe", "#0369a1", "#bae6fd", "#0284c7");
        }
        if (c.contains("perf")) {
            return new CategoryTheme("#f3e8ff", "#6d28d9", "#e9d5ff", "#7c3aed");
        }
        if (c.contains("furn")) {
            return new CategoryTheme("#fef3c7", "#92400e", "#fde68a", "#d97706");
        }
        if (c.contains("make")) {
            return new CategoryTheme("#fce7f3", "#be185d", "#fbcfe8", "#db2777");
        }
        return new CategoryTheme("#f1f5f9", "#334155", "#cbd5e1", "#475569");
    }

    private void populateCategories() {
        if (categoryChipsPane == null || inventoryManager == null) {
            return;
        }

        Set<String> categories = new LinkedHashSet<>();
        categories.add(ALL_CATEGORIES);
        categories.add("Electronics");
        categories.add("Perfumes");
        categories.add("Furniture");
        categories.add("Make up");

        for (Item item : inventoryManager.getAllItems()) {
            if (item.getCategory() != null && !item.getCategory().isBlank()) {
                categories.add(item.getCategory().trim());
            }
        }

        if (!categories.contains(selectedCategory)) {
            selectedCategory = ALL_CATEGORIES;
        }

        categoryChipsPane.getChildren().clear();
        for (String cat : categories) {
            boolean isActive = cat.equalsIgnoreCase(selectedCategory);
            CategoryTheme theme = themeForCategory(cat);

            Button chip = new Button(cat);
            chip.setFocusTraversable(false);
            if (isActive) {
                chip.setStyle(String.format(Locale.US,
                        "-fx-background-color: %s; -fx-text-fill: #ffffff; -fx-border-color: %s; " +
                                "-fx-border-width: 1.5; -fx-background-radius: 999; -fx-border-radius: 999; " +
                                "-fx-font-size: 12px; -fx-font-weight: bold; -fx-padding: 6 14 6 14; -fx-cursor: hand;",
                        theme.activeBgHex(), theme.activeBgHex()));
            } else {
                chip.setStyle(String.format(Locale.US,
                        "-fx-background-color: %s; -fx-text-fill: %s; -fx-border-color: %s; " +
                                "-fx-border-width: 1; -fx-background-radius: 999; -fx-border-radius: 999; " +
                                "-fx-font-size: 12px; -fx-font-weight: bold; -fx-padding: 6 14 6 14; -fx-cursor: hand;",
                        theme.bgHex(), theme.textHex(), theme.borderHex()));
            }

            chip.setOnAction(e -> {
                selectedCategory = cat;
                populateCategories();
                refreshCatalog();
                setStatus("Showing category: " + cat);
            });

            categoryChipsPane.getChildren().add(chip);
        }
    }

    @FXML
    private void handleRefreshCatalog() {
        if (inventoryManager != null) {
            inventoryManager.loadFromDB();
            populateCategories();
            refreshCatalog();
            refreshPurchases();
            setStatus("Catalog and purchases refreshed from database.");
        }
    }

    @FXML
    private void handleRefreshPurchases() {
        refreshPurchases();
        setStatus("Purchases updated from database.");
    }

    @FXML
    private void handleSwitchRole() {
        if (app != null) {
            app.showLoginView();
        }
    }

    @FXML
    private void handleSearch() {
        refreshCatalog();
    }

    @FXML
    private void handleClearSearch() {
        if (txtSearch != null && !txtSearch.getText().isEmpty()) {
            txtSearch.clear();
            refreshCatalog();
            setStatus("Search filter cleared.");
        }
    }

    @FXML
    private void handleFilterChanged() {
        refreshCatalog();
    }

    private void addItemToCart(String sku, int qty) {
        if (inventoryManager == null) {
            return;
        }
        Item item = inventoryManager.getItem(sku);
        if (item == null) {
            setStatus("Product not found.");
            return;
        }
        if (qty <= 0) {
            setStatus("Quantity must be at least 1.");
            return;
        }

        boolean merged = false;
        for (int i = 0; i < orderLines.size(); i++) {
            OrderLine existing = orderLines.get(i);
            if (existing.getItemId().equalsIgnoreCase(item.getItemId())) {
                int combinedQty = existing.getQuantity() + qty;
                orderLines.set(i, new OrderLine(existing.getItemId(), combinedQty, item.getPrice()));
                merged = true;
                break;
            }
        }
        if (!merged) {
            orderLines.add(new OrderLine(item.getItemId(), qty, item.getPrice()));
        }

        if (currentOrder != null && currentOrder.getStatus() == OrderStatus.COMPLETED) {
            currentOrder = null;
        }

        updateOrderUI();
        setStatus("Added " + qty + " x " + item.getName() + " to cart.");
    }

    private void changeLineQuantity(String itemId, int delta) {
        for (int i = 0; i < orderLines.size(); i++) {
            OrderLine existing = orderLines.get(i);
            if (!existing.getItemId().equalsIgnoreCase(itemId)) {
                continue;
            }
            Item item = (inventoryManager != null) ? inventoryManager.getItem(itemId) : null;
            String itemName = (item != null) ? item.getName() : itemId;
            int newQty = existing.getQuantity() + delta;

            if (newQty <= 0) {
                orderLines.remove(i);
                setStatus("Removed " + itemName + " from cart.");
            } else {
                double price = (item != null) ? item.getPrice() : existing.getUnitPrice();
                orderLines.set(i, new OrderLine(existing.getItemId(), newQty, price));
                setStatus(itemName + ": " + newQty + " in cart.");
            }
            updateOrderUI();
            return;
        }
    }

    @FXML
    private void handleClearOrder() {
        orderLines.clear();
        currentOrder = null;
        updateOrderUI();
        setStatus("Cart cleared.");
    }

    private String resolveCustomerName() {
        String customer = txtCustomerName.getText().trim();
        if (customer.isEmpty()) {
            customer = (currentUser != null && !currentUser.getFullName().isBlank())
                    ? currentUser.getFullName()
                    : "Customer";
        }
        return customer;
    }

    @FXML
    private void handleConfirmAndBuy() {
        if (inventoryManager == null) {
            return;
        }
        if (orderLines.isEmpty()) {
            setStatus("Add products to your cart before placing an order.");
            return;
        }

        Order order = buildOrderFromLines(OrderStatus.PENDING);
        if (currentOrder != null && currentOrder.getOrderId() > 0) {
            Order existing = new Order(currentOrder.getOrderId(), order.getCustomerName(),
                    currentOrder.getOrderDate(), OrderStatus.PENDING);
            for (OrderLine line : orderLines) {
                existing.addLine(line);
            }
            order = existing;
        }

        Optional<String> selectedPayment = showCheckoutDialog(order);
        if (selectedPayment.isEmpty()) {
            setStatus("Checkout cancelled. Items remain in your cart.");
            return;
        }

        placeOrder(order, selectedPayment.get());
    }

    private Optional<String> showCheckoutDialog(Order order) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Checkout & Payment");
        dialog.setHeaderText(null);
        dialog.setResizable(false);

        DialogPane dialogPane = dialog.getDialogPane();
        var cssUrl = getClass().getResource("/org/example/demo3/customer.css");
        if (cssUrl == null) {
            cssUrl = CustomerController.class.getResource("customer.css");
        }
        if (cssUrl != null) {
            dialogPane.getStylesheets().add(cssUrl.toExternalForm());
        }
        dialogPane.setPrefWidth(480);
        dialogPane.setStyle("-fx-background-color: #f8fafc; -fx-padding: 0;");

        ButtonType payButtonType = new ButtonType("Place Order", ButtonBar.ButtonData.OK_DONE);
        dialogPane.getButtonTypes().addAll(payButtonType, ButtonType.CANCEL);

        Button payBtn = (Button) dialogPane.lookupButton(payButtonType);
        if (payBtn != null) {
            payBtn.getStyleClass().add("btn-success");
            payBtn.setStyle("-fx-padding: 9 18 9 18; -fx-font-weight: bold; -fx-font-size: 12.5px; -fx-cursor: hand;");
        }
        Button cancelBtn = (Button) dialogPane.lookupButton(ButtonType.CANCEL);
        if (cancelBtn != null) {
            cancelBtn.getStyleClass().add("btn-secondary");
            cancelBtn.setStyle("-fx-padding: 9 16 9 16; -fx-font-size: 12.5px; -fx-cursor: hand;");
        }

        VBox topBanner = new VBox(3);
        topBanner.setPadding(new Insets(16, 20, 16, 20));
        topBanner.setStyle("-fx-background-color: #0f172a;");

        Label lblBannerTitle = new Label("CHECKOUT & PAYMENT");
        lblBannerTitle.setStyle("-fx-text-fill: #ffffff; -fx-font-size: 15px; -fx-font-weight: bold;");

        Label lblBannerSub = new Label("Choose a payment method. The store will confirm your order shortly.");
        lblBannerSub.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");

        topBanner.getChildren().addAll(lblBannerTitle, lblBannerSub);

        VBox body = new VBox(12);
        body.setPadding(new Insets(16, 20, 12, 20));

        HBox customerCard = new HBox(8);
        customerCard.setAlignment(Pos.CENTER_LEFT);
        customerCard.setPadding(new Insets(10, 14, 10, 14));
        customerCard.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-radius: 10; -fx-background-radius: 10;");

        Label lblCustKey = new Label("Customer");
        lblCustKey.setStyle("-fx-text-fill: #64748b; -fx-font-size: 12px; -fx-font-weight: bold;");
        Region custSpacer = new Region();
        HBox.setHgrow(custSpacer, Priority.ALWAYS);
        Label lblCustVal = new Label(order.getCustomerName());
        lblCustVal.setStyle("-fx-text-fill: #0f172a; -fx-font-size: 13px; -fx-font-weight: bold;");
        customerCard.getChildren().addAll(lblCustKey, custSpacer, lblCustVal);

        VBox itemsCard = new VBox(8);
        itemsCard.setPadding(new Insets(12, 14, 12, 14));
        itemsCard.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-radius: 10; -fx-background-radius: 10;");

        Label lblItemsHeader = new Label("Order Summary");
        lblItemsHeader.setStyle("-fx-text-fill: #334155; -fx-font-size: 12px; -fx-font-weight: bold;");
        itemsCard.getChildren().add(lblItemsHeader);

        int totalUnits = 0;
        for (OrderLine line : order.getLines()) {
            Item item = inventoryManager.getItem(line.getItemId());
            String itemName = (item != null) ? item.getName() : line.getItemId();
            totalUnits += line.getQuantity();

            HBox row = new HBox(8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(4, 0, 4, 0));

            Label nameLbl = new Label(itemName);
            nameLbl.setStyle("-fx-text-fill: #0f172a; -fx-font-size: 12.5px; -fx-font-weight: bold;");

            Label qtyBadge = new Label("×" + line.getQuantity());
            qtyBadge.setStyle("-fx-background-color: #eff6ff; -fx-text-fill: #1d4ed8; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 2 7 2 7; -fx-background-radius: 999;");

            Region lineSpacer = new Region();
            HBox.setHgrow(lineSpacer, Priority.ALWAYS);

            Label subLbl = new Label(String.format(Locale.US, "$%,.2f", line.getSubtotal()));
            subLbl.setStyle("-fx-text-fill: #0f172a; -fx-font-size: 12.5px; -fx-font-weight: bold;");

            row.getChildren().addAll(nameLbl, qtyBadge, lineSpacer, subLbl);
            itemsCard.getChildren().add(row);
        }

        VBox paymentCard = new VBox(7);
        paymentCard.setPadding(new Insets(12, 14, 12, 14));
        paymentCard.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-radius: 10; -fx-background-radius: 10;");

        Label lblPayTitle = new Label("Payment Method");
        lblPayTitle.setStyle("-fx-text-fill: #334155; -fx-font-size: 12px; -fx-font-weight: bold;");

        ComboBox<String> cmbPayment = new ComboBox<>(FXCollections.observableArrayList(
                "Cash on Delivery",
                "Credit / Debit Card",
                "E-Wallet / InstaPay"
        ));
        cmbPayment.setValue("Cash on Delivery");
        cmbPayment.setMaxWidth(Double.MAX_VALUE);
        cmbPayment.setStyle("-fx-font-size: 12.5px; -fx-background-radius: 8;");

        paymentCard.getChildren().addAll(lblPayTitle, cmbPayment);

        HBox totalBar = new HBox(10);
        totalBar.setAlignment(Pos.CENTER_LEFT);
        totalBar.setPadding(new Insets(12, 16, 12, 16));
        totalBar.setStyle("-fx-background-color: #ecfdf5; -fx-border-color: #6ee7b7; -fx-border-radius: 10; -fx-background-radius: 10;");

        Label lblUnitsInfo = new Label(totalUnits + (totalUnits == 1 ? " unit" : " units"));
        lblUnitsInfo.setStyle("-fx-text-fill: #047857; -fx-font-size: 12px; -fx-font-weight: bold;");

        Region totalSpacer = new Region();
        HBox.setHgrow(totalSpacer, Priority.ALWAYS);

        Label lblTotalAmount = new Label(String.format(Locale.US, "Total: $%,.2f", order.calculateTotal()));
        lblTotalAmount.setStyle("-fx-text-fill: #065f46; -fx-font-size: 15px; -fx-font-weight: bold;");

        totalBar.getChildren().addAll(lblUnitsInfo, totalSpacer, lblTotalAmount);

        body.getChildren().addAll(customerCard, itemsCard, paymentCard, totalBar);

        VBox rootBox = new VBox(topBanner, body);
        dialogPane.setContent(rootBox);

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && result.get() == payButtonType) {
            return Optional.ofNullable(cmbPayment.getValue());
        }
        return Optional.empty();
    }

    private void placeOrder(Order order, String paymentMethod) {
        Order placed = inventoryManager.submitOrder(order);
        if (placed == null) {
            setStatus("Could not place the order. Please try again.");
            return;
        }

        StringBuilder receipt = new StringBuilder();
        receipt.append("ORDER PLACED — WAITING FOR STORE APPROVAL\n");
        receipt.append("Order ID: #").append(placed.getOrderId()).append("\n");
        receipt.append("Customer: ").append(order.getCustomerName()).append("\n");
        receipt.append("Payment Method: ").append(paymentMethod).append("\n");
        for (OrderLine line : order.getLines()) {
            Item item = inventoryManager.getItem(line.getItemId());
            String itemName = (item != null) ? item.getName() : line.getItemId();
            receipt.append(String.format(Locale.US, "- %s (%s): %d x $%.2f = $%.2f%n",
                    itemName, line.getItemId(), line.getQuantity(), line.getUnitPrice(), line.getSubtotal()));
        }
        receipt.append(String.format(Locale.US, "Total: $%.2f%n", order.calculateTotal()));
        receipt.append("Follow its progress in the Orders tab.");

        txtReceiptArea.setText(receipt.toString());
        if (ordersTabPane != null) {
            ordersTabPane.getSelectionModel().select(0);
        }

        orderLines.clear();
        currentOrder = null;
        lastOrdersSignature = "";
        updateOrderUI();
        refreshPurchases();
        showPanel(PanelMode.REPORT);
        setStatus("Order #" + placed.getOrderId() + " placed — waiting for the store to accept it.");
    }

    private void showReceipt(String text) {
        txtReceiptArea.setText(text);
        if (ordersTabPane != null && receiptTab != null) {
            ordersTabPane.getSelectionModel().select(receiptTab);
        }
    }

    private Order buildOrderFromLines(OrderStatus status) {
        String customer = txtCustomerName.getText().trim();
        if (customer.isEmpty()) {
            customer = (currentUser != null && !currentUser.getFullName().isBlank())
                    ? currentUser.getFullName()
                    : "Customer";
        }
        Order order = new Order(0, customer, new Date(), status);
        for (OrderLine line : orderLines) {
            order.addLine(line);
        }
        return order;
    }

    private void refreshCatalog() {
        if (inventoryManager == null || productsTilePane == null) {
            return;
        }
        String query = (txtSearch != null) ? txtSearch.getText().trim().toLowerCase() : "";
        boolean inStockOnly = (chkInStockOnly != null) && chkInStockOnly.isSelected();

        List<Item> filtered = new ArrayList<>();
        for (Item item : inventoryManager.getAllItems()) {
            String itemCat = (item.getCategory() != null) ? item.getCategory().trim() : "";
            boolean matchesCategory = ALL_CATEGORIES.equalsIgnoreCase(selectedCategory)
                    || itemCat.equalsIgnoreCase(selectedCategory);
            boolean matchesQuery = query.isEmpty()
                    || item.getName().toLowerCase().contains(query)
                    || item.getItemId().toLowerCase().contains(query)
                    || itemCat.toLowerCase().contains(query);
            boolean matchesStock = !inStockOnly || item.getQuantity() > 0;
            if (matchesCategory && matchesQuery && matchesStock) {
                filtered.add(item);
            }
        }

        productsTilePane.getChildren().clear();
        if (filtered.isEmpty()) {
            Label emptyLbl = new Label("No products match your current filter.");
            emptyLbl.getStyleClass().add("muted-text");
            productsTilePane.getChildren().add(emptyLbl);
            return;
        }

        for (Item item : filtered) {
            VBox card = createProductCard(item);
            StackPane hoverZone = new StackPane(card);
            hoverZone.setOnMouseEntered(e -> card.setTranslateY(-3));
            hoverZone.setOnMouseExited(e -> card.setTranslateY(0));
            productsTilePane.getChildren().add(hoverZone);
        }
    }

    private VBox createProductCard(Item item) {
        VBox card = new VBox(8);
        boolean isSelected = item.getItemId().equalsIgnoreCase(selectedSku);
        card.getStyleClass().add(isSelected ? "product-card-selected" : "product-card");

        Canvas artwork = createItemArtwork(item);

        int qtyInStock = item.getQuantity();
        String badgeText;
        String badgeStyle;
        if (qtyInStock <= 0) {
            badgeText = "Out of stock";
            badgeStyle = "-fx-background-color: #dc2626; -fx-text-fill: #ffffff;";
        } else if (qtyInStock <= LOW_STOCK_THRESHOLD) {
            badgeText = "Only " + qtyInStock + " left";
            badgeStyle = "-fx-background-color: #f59e0b; -fx-text-fill: #412402;";
        } else {
            badgeText = qtyInStock + " in stock";
            badgeStyle = "-fx-background-color: rgba(15,23,42,0.72); -fx-text-fill: #ffffff;";
        }
        Label stockBadge = new Label(badgeText);
        stockBadge.setStyle(badgeStyle + " -fx-font-size: 10.5px; -fx-font-weight: bold; -fx-padding: 3 8 3 8; -fx-background-radius: 999;");

        StackPane visualBox = new StackPane(artwork, stockBadge);
        StackPane.setAlignment(stockBadge, Pos.TOP_RIGHT);
        StackPane.setMargin(stockBadge, new Insets(8));

        Label catLabel = new Label(item.getCategory());
        catLabel.getStyleClass().addAll("product-cat", categoryClass(item.getCategory()));

        Label nameLabel = new Label(item.getName());
        nameLabel.getStyleClass().add("product-title");
        nameLabel.setWrapText(true);

        Label skuLabel = new Label(item.getItemId());
        skuLabel.getStyleClass().add("product-sku");

        Label priceLabel = new Label(String.format(Locale.US, "$%,.2f", item.getPrice()));
        priceLabel.getStyleClass().add("product-price");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button quickAddBtn = new Button("+ Add");
        quickAddBtn.getStyleClass().add("btn-primary");
        quickAddBtn.setStyle("-fx-padding: 5 10 5 10; -fx-font-size: 11.5px;");
        quickAddBtn.setDisable(qtyInStock <= 0);
        PauseTransition resetAddLabel = new PauseTransition(Duration.millis(1200));
        resetAddLabel.setOnFinished(ev -> {
            quickAddBtn.setText("+ Add");
            quickAddBtn.getStyleClass().remove("btn-added");
        });
        quickAddBtn.setOnAction(e -> {
            e.consume();
            addItemToCart(item.getItemId(), 1);
            quickAddBtn.setText("✓ Added");
            if (!quickAddBtn.getStyleClass().contains("btn-added")) {
                quickAddBtn.getStyleClass().add("btn-added");
            }
            resetAddLabel.playFromStart();
        });

        HBox bottomRow = new HBox(6, priceLabel, spacer, quickAddBtn);
        bottomRow.setAlignment(Pos.CENTER_LEFT);

        card.getChildren().addAll(visualBox, catLabel, nameLabel, skuLabel, bottomRow);
        card.setOnMouseClicked(e -> selectItem(item));
        return card;
    }

    private void selectItem(Item item) {
        this.selectedSku = item.getItemId();
        refreshCatalog();
        setStatus("Selected: " + item.getName() + " (" + item.getItemId() + ")");
    }

    private Canvas createItemArtwork(Item item) {
        double scale = 208.0 / 190.0;
        Canvas canvas = new Canvas(208, 105 * scale);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.scale(scale, scale);

        String sku = (item.getItemId() != null) ? item.getItemId().trim().toLowerCase(Locale.ROOT) : "";
        String cat = (item.getCategory() != null) ? item.getCategory().trim().toLowerCase(Locale.ROOT) : "";
        String name = (item.getName() != null) ? item.getName().trim().toLowerCase(Locale.ROOT) : "";

        Color bgStart;
        Color accent;
        if (cat.contains("elect")) {
            bgStart = Color.web("#dbeafe");
            accent = Color.web("#1d4ed8");
        } else if (cat.contains("furn")) {
            bgStart = Color.web("#fef3c7");
            accent = Color.web("#92400e");
        } else if (cat.contains("perf")) {
            bgStart = Color.web("#ede9fe");
            accent = Color.web("#6d28d9");
        } else if (cat.contains("make")) {
            bgStart = Color.web("#fce7f3");
            accent = Color.web("#be185d");
        } else {
            bgStart = Color.web("#e2e8f0");
            accent = Color.web("#334155");
        }

        gc.setFill(bgStart);
        gc.fillRoundRect(0, 0, 190, 105, 14, 14);

        gc.setFill(accent.deriveColor(0, 1, 1, 0.14));
        gc.fillOval(125, -20, 90, 90);

        gc.setStroke(accent);
        gc.setFill(accent);
        gc.setLineWidth(2.5);

        boolean isFoundation = name.contains("foundation") || sku.equals("mkp-402");
        boolean isLipstick = !isFoundation && (name.contains("lip") || sku.equals("mkp-401"));
        boolean isHeadphone = !isFoundation && !isLipstick && (name.contains("headphone") || name.contains("ear") || sku.equals("elc-101"));
        boolean isPhone = !isFoundation && !isLipstick && !isHeadphone && (name.contains("phone") || name.contains("mobile"));
        boolean isKeyboard = !isFoundation && !isLipstick && !isHeadphone && (name.contains("keyboard") || sku.equals("elc-102"));
        boolean isChair = !isFoundation && !isLipstick && !isHeadphone && (name.contains("chair") || sku.equals("frn-201"));
        boolean isDesk = !isFoundation && !isLipstick && !isHeadphone && (name.contains("desk") || sku.equals("frn-202"));
        boolean isPerfume = !isFoundation && !isLipstick && !isHeadphone && (name.contains("perfume") || name.contains("mist") || cat.contains("perf"));

        if (isFoundation) {
            gc.fillRoundRect(88, 18, 14, 9, 3, 3);
            gc.fillRect(93, 27, 4, 7);
            gc.strokeRoundRect(73, 34, 44, 50, 8, 8);
            gc.setFill(accent.deriveColor(0, 1, 1, 0.35));
            gc.fillRoundRect(76, 48, 38, 33, 6, 6);
        } else if (isLipstick) {
            gc.fillRoundRect(82, 52, 26, 30, 5, 5);
            gc.fillRoundRect(86, 24, 18, 28, 5, 5);
        } else if (isHeadphone) {
            gc.setLineWidth(4.0);
            gc.strokeArc(66, 22, 58, 46, 0, 180, javafx.scene.shape.ArcType.OPEN);
            gc.setLineWidth(2.5);
            gc.strokeLine(66, 45, 66, 52);
            gc.strokeLine(124, 45, 124, 52);
            gc.fillRoundRect(58, 48, 14, 28, 6, 6);
            gc.fillRoundRect(118, 48, 14, 28, 6, 6);
        } else if (isPhone) {
            gc.strokeRoundRect(77, 20, 36, 64, 8, 8);
            gc.fillOval(92, 74, 6, 6);
        } else if (isKeyboard) {
            gc.strokeRoundRect(52, 36, 86, 34, 6, 6);
            for (int r = 0; r < 2; r++) {
                for (int c = 0; c < 5; c++) {
                    gc.fillRect(60 + c * 14, 44 + r * 11, 9, 6);
                }
            }
        } else if (isChair) {
            gc.strokeRoundRect(74, 24, 42, 32, 6, 6);
            gc.fillRoundRect(70, 56, 50, 8, 4, 4);
            gc.strokeLine(76, 64, 72, 84);
            gc.strokeLine(114, 64, 118, 84);
        } else if (isDesk) {
            gc.fillRoundRect(52, 42, 86, 9, 4, 4);
            gc.strokeLine(62, 51, 62, 82);
            gc.strokeLine(128, 51, 128, 82);
        } else if (isPerfume) {
            gc.fillRect(88, 22, 14, 10);
            gc.strokeRoundRect(72, 32, 46, 50, 10, 10);
            gc.setFill(accent.deriveColor(0, 1, 1, 0.25));
            gc.fillRoundRect(75, 44, 40, 35, 7, 7);
        } else {
            gc.strokeRoundRect(68, 28, 54, 50, 10, 10);
            gc.fillOval(87, 45, 16, 16);
        }

        return canvas;
    }

    private void refreshPurchases() {
        if (dbManager == null) {
            return;
        }
        String targetCustomer = (txtCustomerName != null && !txtCustomerName.getText().isBlank())
                ? txtCustomerName.getText().trim()
                : (currentUser != null ? currentUser.getFullName() : "");

        List<Order> orders = dbManager.loadOrdersForCustomer(targetCustomer);
        updateReportStats(orders);

        StringBuilder signature = new StringBuilder();
        for (Order order : orders) {
            signature.append(order.getOrderId()).append(':').append(order.getStatus())
                    .append(':').append(order.getTotalAmount()).append(':')
                    .append(order.getCancelReason()).append(':')
                    .append(order.getStatus() == OrderStatus.PENDING ? dbManager.getQueuePosition(order.getOrderId()) : 0)
                    .append(';');
        }
        if (signature.toString().equals(lastOrdersSignature)) {
            return;
        }
        lastOrdersSignature = signature.toString();
        renderOrders(orders);
    }

    private void renderOrders(List<Order> orders) {
        ordersBox.getChildren().clear();
        if (orders.isEmpty()) {
            Label empty = new Label("You have no orders yet. Add products to your cart and place your first order.");
            empty.setWrapText(true);
            empty.getStyleClass().add("muted-text");
            ordersBox.getChildren().add(empty);
            return;
        }
        for (Order order : orders) {
            ordersBox.getChildren().add(buildOrderCard(order));
        }
    }

    private VBox buildOrderCard(Order order) {
        VBox card = new VBox(10);
        card.getStyleClass().add("order-card");
        OrderStatus status = order.getStatus();

        Label title = new Label("Order #" + order.getOrderId());
        title.getStyleClass().add("order-card-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label pill = new Label(status.name());
        pill.getStyleClass().addAll("order-pill", "order-pill-" + status.name().toLowerCase(Locale.ROOT));
        HBox header = new HBox(8, title, spacer, pill);
        header.setAlignment(Pos.CENTER_LEFT);

        Label meta = new Label("Placed " + formatPlaced(order.getOrderDate()) + " · "
                + String.format(Locale.US, "$%,.2f", order.getTotalAmount()));
        meta.getStyleClass().add("order-card-meta");
        card.getChildren().addAll(header, meta);

        if (status == OrderStatus.CANCELLED) {
            String reason = (order.getCancelReason() == null || order.getCancelReason().isBlank())
                    ? "This order was cancelled." : order.getCancelReason();
            Label reasonLabel = new Label("Reason: " + reason);
            reasonLabel.setWrapText(true);
            reasonLabel.getStyleClass().add("reason-text");
            HBox reasonBox = new HBox(reasonLabel);
            reasonBox.getStyleClass().add("reason-box");
            card.getChildren().add(reasonBox);
        } else {
            card.getChildren().add(buildTracker(order));
        }

        if (!order.getLines().isEmpty()) {
            VBox lines = new VBox(4);
            lines.getStyleClass().add("order-lines");
            for (OrderLine line : order.getLines()) {
                Item item = (inventoryManager != null) ? inventoryManager.getItem(line.getItemId()) : null;
                String name = (item != null) ? item.getName() : line.getItemId();
                Label nameLbl = new Label(name + " × " + line.getQuantity());
                nameLbl.getStyleClass().add("order-line-name");
                Region lineSpacer = new Region();
                HBox.setHgrow(lineSpacer, Priority.ALWAYS);
                Label priceLbl = new Label(String.format(Locale.US, "$%,.2f", line.getSubtotal()));
                priceLbl.getStyleClass().add("order-line-price");
                HBox row = new HBox(8, nameLbl, lineSpacer, priceLbl);
                row.setAlignment(Pos.CENTER_LEFT);
                lines.getChildren().add(row);
            }
            card.getChildren().add(lines);
        }

        if (status == OrderStatus.PENDING) {
            Button edit = new Button("Edit order");
            edit.getStyleClass().add("btn-secondary");
            edit.setOnAction(e -> loadPendingOrderIntoCart(order.getOrderId()));
            Button cancel = new Button("Cancel order");
            cancel.getStyleClass().add("btn-danger");
            cancel.setOnAction(e -> cancelOwnOrder(order));
            HBox actions = new HBox(8, edit, cancel);
            actions.setAlignment(Pos.CENTER_LEFT);
            card.getChildren().add(actions);
        }
        return card;
    }

    private HBox buildTracker(Order order) {
        OrderStatus status = order.getStatus();
        int current = (status == OrderStatus.PENDING) ? 0 : (status == OrderStatus.PROCESSING ? 1 : 3);
        String[] names = {"Pending", "Processing", "Completed"};

        HBox tracker = new HBox();
        tracker.setAlignment(Pos.TOP_LEFT);
        for (int i = 0; i < 3; i++) {
            boolean done = i < current;
            boolean now = i == current;

            Label circle = new Label(done ? "✓" : String.valueOf(i + 1));
            circle.getStyleClass().addAll("step-circle", done ? "step-done" : (now ? "step-current" : "step-todo"));

            Label name = new Label(names[i]);
            name.getStyleClass().add("step-name");
            if (!done && !now) {
                name.getStyleClass().add("step-name-todo");
            }

            VBox step = new VBox(4, circle, name);
            step.setAlignment(Pos.TOP_CENTER);
            step.setMinWidth(72);

            if (now) {
                String sub = null;
                if (status == OrderStatus.PENDING) {
                    int position = dbManager != null ? dbManager.getQueuePosition(order.getOrderId()) : -1;
                    sub = position <= 0 ? "Waiting" : (position == 1 ? "Next in queue" : ordinal(position) + " in queue");
                } else if (status == OrderStatus.PROCESSING) {
                    sub = "Being prepared";
                }
                if (sub != null) {
                    Label subLabel = new Label(sub);
                    subLabel.getStyleClass().add("step-sub");
                    step.getChildren().add(subLabel);
                }
            }
            tracker.getChildren().add(step);

            if (i < 2) {
                Region line = new Region();
                line.getStyleClass().addAll("step-line", i < current ? "step-line-done" : "step-line-todo");
                HBox.setHgrow(line, Priority.ALWAYS);
                HBox.setMargin(line, new Insets(12, 4, 0, 4));
                tracker.getChildren().add(line);
            }
        }
        return tracker;
    }

    private void cancelOwnOrder(Order order) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Cancel Order");
        confirm.setHeaderText("Cancel order #" + order.getOrderId() + "?");
        confirm.setContentText("The store has not accepted it yet, so you can cancel it now.");
        Optional<ButtonType> answer = confirm.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }
        boolean ok = dbManager.cancelOrder(order.getOrderId(), "Cancelled by the customer.");
        lastOrdersSignature = "";
        refreshPurchases();
        setStatus(ok ? "Cancelled order #" + order.getOrderId() + "."
                : "Could not cancel order #" + order.getOrderId() + " because the store already accepted it.");
    }

    private String ordinal(int n) {
        int mod100 = n % 100;
        if (mod100 >= 11 && mod100 <= 13) {
            return n + "th";
        }
        return switch (n % 10) {
            case 1 -> n + "st";
            case 2 -> n + "nd";
            case 3 -> n + "rd";
            default -> n + "th";
        };
    }

    private String formatPlaced(Date date) {
        if (date == null) {
            return "—";
        }
        LocalDateTime dt = LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        long days = ChronoUnit.DAYS.between(dt.toLocalDate(), LocalDate.now());
        String time = dt.format(DateTimeFormatter.ofPattern("HH:mm"));
        if (days <= 0) {
            return "today " + time;
        }
        if (days == 1) {
            return "yesterday " + time;
        }
        if (days < 7) {
            return days + " days ago";
        }
        return dt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private void updateOrderUI() {
        int totalQty = 0;
        double totalAmount = 0.0;

        for (OrderLine line : orderLines) {
            totalQty += line.getQuantity();
            totalAmount += line.getSubtotal();
        }

        if (lblCartBadge != null && btnCart != null) {
            lblCartBadge.setText(String.valueOf(totalQty));
            btnCart.setGraphic(totalQty > 0 ? lblCartBadge : null);
        }

        cartListView.setItems(FXCollections.observableArrayList(orderLines));
        lblCartSummary.setText(totalQty + (totalQty == 1 ? " unit" : " units"));
        lblCartTotal.setText(String.format(Locale.US, "$%,.2f", totalAmount));

        if (orderLines.isEmpty()) {
            lblOrderStatus.setText("Empty");
            lblOrderStatus.getStyleClass().setAll("label", "status-pill", "pill-empty");
        } else if (currentOrder != null && currentOrder.getOrderId() > 0
                && currentOrder.getStatus() == OrderStatus.PENDING) {
            lblOrderStatus.setText("Pending #" + currentOrder.getOrderId());
            lblOrderStatus.getStyleClass().setAll("label", "status-pill", "pill-pending");
        } else {
            lblOrderStatus.setText("Draft");
            lblOrderStatus.getStyleClass().setAll("label", "status-pill", "pill-draft");
        }
    }

    private void setStatus(String message) {
        lblStatus.setText(message);
        String m = (message == null) ? "" : message.toLowerCase(Locale.ROOT);

        String level;
        String icon;
        if (m.startsWith("could not") || m.contains("insufficient") || m.contains("not found")
                || m.contains("is empty") || m.contains("at least") || m.startsWith("add products")) {
            level = "bar-error";
            icon = "!";
        } else if (m.startsWith("added") || m.startsWith("removed") || m.startsWith("loaded")
                || m.contains("completed") || m.contains("saved") || m.contains("paid")
                || m.contains("refreshed") || m.contains("updated") || m.contains("cleared")
                || m.contains("placed") || m.startsWith("cancelled")) {
            level = "bar-success";
            icon = "✓";
        } else {
            level = "bar-info";
            icon = "i";
        }

        if (statusBar != null) {
            statusBar.getStyleClass().removeAll("bar-success", "bar-error", "bar-info");
            statusBar.getStyleClass().add(level);
        }
        if (lblStatusIcon != null) {
            lblStatusIcon.setText(icon);
        }
    }
}
