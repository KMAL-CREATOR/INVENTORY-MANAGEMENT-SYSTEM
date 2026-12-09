package org.example.demo3;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public class DatabaseManager {
    private static final String EMBEDDED_URL = "jdbc:h2:./data/inventory_db;MODE=MySQL;AUTO_SERVER=TRUE";
    private static final String SEED_RESOURCE = "/org/example/demo3/seed.sql";

    private final String dbUrl;
    private final String dbUser;
    private final String dbPass;
    private final boolean embedded;

    private Connection connection;

    public DatabaseManager() {
        Properties props = loadProperties();
        String url = firstNonBlank(System.getenv("DB_URL"), props.getProperty("db.url"));
        String user = firstNonBlank(System.getenv("DB_USER"), props.getProperty("db.user"));
        String pass = firstNonBlank(System.getenv("DB_PASS"), props.getProperty("db.password"));

        if (url == null) {
            this.dbUrl = EMBEDDED_URL;
            this.dbUser = "sa";
            this.dbPass = "";
        } else {
            this.dbUrl = url;
            this.dbUser = (user == null) ? "root" : user;
            this.dbPass = (pass == null) ? "" : pass;
        }
        this.embedded = this.dbUrl.startsWith("jdbc:h2:");
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a.trim();
        }
        if (b != null && !b.isBlank()) {
            return b.trim();
        }
        return null;
    }

    private Properties loadProperties() {
        Properties props = new Properties();
        Path file = Paths.get("db.properties");
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.out.println("Could not read db.properties: " + e.getMessage());
            }
        }
        return props;
    }

    public void connect() {
        try {
            if (connection == null || connection.isClosed()) {
                connection = DriverManager.getConnection(dbUrl, dbUser, dbPass);
                ensureSchema();
                ensureOrderColumns();
                ensureOwnerAccount();
                seedIfEmpty();
            }
        } catch (SQLException e) {
            System.out.println("DB Connection Error: " + e.getMessage());
        }
    }

    private void ensureSchema() {
        if (connection == null) {
            return;
        }
        String[] statements = {
                "CREATE TABLE IF NOT EXISTS Category (" +
                        "category_id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "name VARCHAR(60) NOT NULL UNIQUE, " +
                        "description TEXT)",

                "CREATE TABLE IF NOT EXISTS Item (" +
                        "item_id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "sku VARCHAR(20) NOT NULL UNIQUE, " +
                        "name VARCHAR(100) NOT NULL, " +
                        "category_id INT, " +
                        "price DECIMAL(10, 2) NOT NULL, " +
                        "quantity INT NOT NULL DEFAULT 0, " +
                        "reorder_level INT NOT NULL DEFAULT 5, " +
                        "CONSTRAINT fk_item_category FOREIGN KEY (category_id) " +
                        "REFERENCES Category(category_id) ON UPDATE CASCADE ON DELETE SET NULL)",

                "CREATE TABLE IF NOT EXISTS Orders (" +
                        "order_id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "customer_name VARCHAR(100) NOT NULL, " +
                        "order_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                        "status VARCHAR(20) NOT NULL DEFAULT 'PENDING', " +
                        "total_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00, " +
                        "cancel_reason VARCHAR(255) NULL)",

                "CREATE TABLE IF NOT EXISTS Order_Item (" +
                        "order_item_id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "order_id INT NOT NULL, " +
                        "item_id INT NOT NULL, " +
                        "quantity INT NOT NULL, " +
                        "unit_price DECIMAL(10, 2) NOT NULL, " +
                        "CONSTRAINT fk_oi_order FOREIGN KEY (order_id) REFERENCES Orders(order_id) ON DELETE CASCADE, " +
                        "CONSTRAINT fk_oi_item FOREIGN KEY (item_id) REFERENCES Item(item_id) ON UPDATE CASCADE ON DELETE RESTRICT)",

                "CREATE TABLE IF NOT EXISTS Sales (" +
                        "sale_id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "order_id INT NOT NULL UNIQUE, " +
                        "sale_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                        "total_amount DECIMAL(10, 2) NOT NULL, " +
                        "CONSTRAINT fk_sales_order FOREIGN KEY (order_id) REFERENCES Orders(order_id) ON DELETE RESTRICT)",

                "CREATE TABLE IF NOT EXISTS Stock_Movement (" +
                        "movement_id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "item_id INT NOT NULL, " +
                        "change_qty INT NOT NULL, " +
                        "movement_type VARCHAR(10) NOT NULL, " +
                        "movement_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                        "note VARCHAR(200), " +
                        "CONSTRAINT fk_sm_item FOREIGN KEY (item_id) REFERENCES Item(item_id) ON UPDATE CASCADE ON DELETE RESTRICT)",

                "CREATE TABLE IF NOT EXISTS Users (" +
                        "user_id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "username VARCHAR(60) NOT NULL UNIQUE, " +
                        "full_name VARCHAR(120) NOT NULL, " +
                        "phone VARCHAR(30) NOT NULL, " +
                        "role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER', " +
                        "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)"
        };
        for (String sql : statements) {
            try (Statement st = connection.createStatement()) {
                st.execute(sql);
            } catch (SQLException e) {
                System.out.println("Ensure Schema Error: " + e.getMessage());
            }
        }
    }

    private void ensureOrderColumns() {
        if (connection == null) {
            return;
        }
        try (Statement st = connection.createStatement()) {
            st.executeQuery("SELECT cancel_reason FROM Orders WHERE 1 = 0").close();
        } catch (SQLException missing) {
            try (Statement alter = connection.createStatement()) {
                alter.execute("ALTER TABLE Orders ADD COLUMN cancel_reason VARCHAR(255) NULL");
            } catch (SQLException e) {
                System.out.println("Ensure Orders columns error: " + e.getMessage());
            }
        }
    }

    private void ensureOwnerAccount() {
        if (connection == null) {
            return;
        }
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT 1 FROM Users WHERE LOWER(username) = 'owner'")) {
            if (rs.next()) {
                return;
            }
        } catch (SQLException e) {
            System.out.println("Check Owner Error: " + e.getMessage());
            return;
        }
        try (Statement st = connection.createStatement()) {
            st.execute("INSERT INTO Users (username, full_name, phone, role) " +
                    "VALUES ('owner', 'Store Owner', '0000', 'OWNER')");
        } catch (SQLException e) {
            System.out.println("Seed Owner Error: " + e.getMessage());
        }
    }

    private void seedIfEmpty() {
        if (!embedded || connection == null) {
            return;
        }
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM Item")) {
            if (rs.next() && rs.getInt(1) > 0) {
                return;
            }
        } catch (SQLException e) {
            System.out.println("Seed Check Error: " + e.getMessage());
            return;
        }

        InputStream in = DatabaseManager.class.getResourceAsStream(SEED_RESOURCE);
        if (in == null) {
            System.out.println("Seed file not found: " + SEED_RESOURCE);
            return;
        }

        StringBuilder script = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                    continue;
                }
                script.append(line).append('\n');
            }
        } catch (IOException e) {
            System.out.println("Seed Read Error: " + e.getMessage());
            return;
        }

        for (String statement : script.toString().split(";\\s*\\n")) {
            String sql = statement.trim();
            if (sql.endsWith(";")) {
                sql = sql.substring(0, sql.length() - 1);
            }
            if (sql.isEmpty()) {
                continue;
            }
            try (Statement st = connection.createStatement()) {
                st.execute(sql);
            } catch (SQLException e) {
                System.out.println("Seed Statement Error: " + e.getMessage() + " | " + sql);
            }
        }
        restartIdentities();
        System.out.println("Embedded database created and filled with sample data.");
    }

    private void restartIdentities() {
        String[][] columns = {
                {"Category", "category_id"}, {"Item", "item_id"}, {"Orders", "order_id"},
                {"Order_Item", "order_item_id"}, {"Sales", "sale_id"},
                {"Stock_Movement", "movement_id"}, {"Users", "user_id"}
        };
        for (String[] c : columns) {
            int next = 1;
            try (Statement st = connection.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(" + c[1] + "), 0) + 1 FROM " + c[0])) {
                if (rs.next()) {
                    next = rs.getInt(1);
                }
            } catch (SQLException e) {
                System.out.println("Identity Read Error: " + e.getMessage());
                continue;
            }
            try (Statement st = connection.createStatement()) {
                st.execute("ALTER TABLE " + c[0] + " ALTER COLUMN " + c[1] + " RESTART WITH " + next);
            } catch (SQLException e) {
                System.out.println("Identity Restart Error: " + e.getMessage());
            }
        }
    }

    public boolean usernameExists(String username) {
        connect();
        if (connection == null || username == null || username.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM Users WHERE LOWER(username) = LOWER(?) LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            System.out.println("Check Username Error: " + e.getMessage());
            return false;
        }
    }

    // تسجيل مستخدم جديد لأول مرة بدور CUSTOMER
    public boolean registerUser(String username, String fullName, String phone) {
        connect();
        if (connection == null) {
            return false;
        }
        if (usernameExists(username)) {
            return false;
        }
        String sql = "INSERT INTO Users (username, full_name, phone, role) VALUES (?, ?, ?, 'CUSTOMER')";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            ps.setString(2, fullName.trim());
            ps.setString(3, phone.trim());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Register User Error: " + e.getMessage());
            return false;
        }
    }

    // التحقق من تسجيل الدخول بالـ username والـ phone المخزن في الداتابيز
    public User findUser(String username, String phone) {
        connect();
        if (connection == null || username == null || phone == null) {
            return null;
        }
        String sql = "SELECT user_id, username, full_name, phone, role " +
                "FROM Users WHERE LOWER(username) = LOWER(?) AND phone = ? LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            ps.setString(2, phone.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new User(
                            rs.getInt("user_id"),
                            rs.getString("username"),
                            rs.getString("full_name"),
                            rs.getString("phone"),
                            rs.getString("role")
                    );
                }
            }
        } catch (SQLException e) {
            System.out.println("Find User Error: " + e.getMessage());
        }
        return null;
    }

    private int ensureCategoryAndGetId(String categoryName) throws SQLException {
        String cleanName = (categoryName == null || categoryName.isBlank()) ? "General" : categoryName.trim();

        String selectSql = "SELECT category_id FROM Category WHERE name = ?";
        try (PreparedStatement ps = connection.prepareStatement(selectSql)) {
            ps.setString(1, cleanName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("category_id");
                }
            }
        }

        String insertSql = "INSERT INTO Category (name, description) VALUES (?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanName);
            ps.setString(2, "Auto-created category");
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }
        throw new SQLException("Failed to resolve category_id for: " + cleanName);
    }

    public void saveItem(Item item) {
        connect();
        if (connection == null) {
            return;
        }
        String updateSql = "UPDATE Item SET name = ?, category_id = ?, price = ?, quantity = ?, reorder_level = ? WHERE sku = ?";
        String insertSql = "INSERT INTO Item (sku, name, category_id, price, quantity, reorder_level) VALUES (?, ?, ?, ?, ?, ?)";
        try {
            int catId = ensureCategoryAndGetId(item.getCategory());
            try (PreparedStatement up = connection.prepareStatement(updateSql)) {
                up.setString(1, item.getName());
                up.setInt(2, catId);
                up.setDouble(3, item.getPrice());
                up.setInt(4, item.getQuantity());
                up.setInt(5, item.getReorderLevel());
                up.setString(6, item.getItemId());
                if (up.executeUpdate() > 0) {
                    return;
                }
            }
            try (PreparedStatement ins = connection.prepareStatement(insertSql)) {
                ins.setString(1, item.getItemId());
                ins.setString(2, item.getName());
                ins.setInt(3, catId);
                ins.setDouble(4, item.getPrice());
                ins.setInt(5, item.getQuantity());
                ins.setInt(6, item.getReorderLevel());
                ins.executeUpdate();
            }
        } catch (SQLException e) {
            System.out.println("Save Item Error: " + e.getMessage());
        }
    }

    public List<Item> loadItems() {
        connect();
        List<Item> items = new ArrayList<>();
        if (connection == null) {
            return items;
        }
        String sql = "SELECT i.sku, i.name, COALESCE(c.name, 'General') AS category_name, " +
                "i.price, i.quantity, i.reorder_level " +
                "FROM Item i LEFT JOIN Category c ON i.category_id = c.category_id";
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                items.add(new Item(
                        rs.getString("sku"),
                        rs.getString("name"),
                        rs.getString("category_name"),
                        rs.getDouble("price"),
                        rs.getInt("quantity"),
                        rs.getInt("reorder_level")
                ));
            }
        } catch (SQLException e) {
            System.out.println("Load Items Error: " + e.getMessage());
        }
        return items;
    }

    public void deleteItem(String itemId) {
        connect();
        if (connection == null) {
            return;
        }
        String sql = "DELETE FROM Item WHERE sku = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, itemId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.out.println("Delete Item Error: " + e.getMessage());
        }
    }

    public int saveOrder(Order order) {
        connect();
        if (connection == null) {
            return -1;
        }
        String orderSql = "INSERT INTO Orders (customer_name, order_date, status, total_amount) VALUES (?, ?, ?, ?)";
        String itemLookupSql = "SELECT item_id FROM Item WHERE sku = ?";
        String lineSql = "INSERT INTO Order_Item (order_id, item_id, quantity, unit_price) VALUES (?, ?, ?, ?)";

        try {
            connection.setAutoCommit(false);
            int generatedOrderId = -1;

            try (PreparedStatement ps = connection.prepareStatement(orderSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, order.getCustomerName());
                ps.setTimestamp(2, new Timestamp(order.getOrderDate().getTime()));
                ps.setString(3, order.getStatus().name());
                ps.setDouble(4, order.calculateTotal());
                ps.executeUpdate();

                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        generatedOrderId = keys.getInt(1);
                    }
                }
            }

            if (generatedOrderId > 0) {
                try (PreparedStatement lookupPs = connection.prepareStatement(itemLookupSql);
                     PreparedStatement linePs = connection.prepareStatement(lineSql)) {
                    for (OrderLine line : order.getLines()) {
                        lookupPs.setString(1, line.getItemId());
                        try (ResultSet rs = lookupPs.executeQuery()) {
                            if (rs.next()) {
                                int dbItemId = rs.getInt("item_id");
                                linePs.setInt(1, generatedOrderId);
                                linePs.setInt(2, dbItemId);
                                linePs.setInt(3, line.getQuantity());
                                linePs.setDouble(4, line.getUnitPrice());
                                linePs.executeUpdate();
                            }
                        }
                    }
                }
            }

            connection.commit();
            return generatedOrderId;
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
            }
            System.out.println("Save Order Error: " + e.getMessage());
            return -1;
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
        }
    }

    public void updateOrderStatus(int orderId, OrderStatus status, double totalAmount) {
        if (orderId <= 0) {
            return;
        }
        connect();
        if (connection == null) {
            return;
        }
        String sql = "UPDATE Orders SET status = ?, total_amount = ? WHERE order_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setDouble(2, totalAmount);
            ps.setInt(3, orderId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.out.println("Update Order Status Error: " + e.getMessage());
        }
    }

    public List<Order> loadPendingOrders() {
        return loadOrdersByStatus("PENDING");
    }

    private void loadOrderLinesIntoOrder(Order order) {
        if (order == null || connection == null) {
            return;
        }
        String sql = "SELECT i.sku AS display_sku, oi.quantity, oi.unit_price " +
                "FROM Order_Item oi JOIN Item i ON oi.item_id = i.item_id " +
                "WHERE oi.order_id = ? ORDER BY oi.order_item_id";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, order.getOrderId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String sku = rs.getString("display_sku");
                    int qty = rs.getInt("quantity");
                    double price = rs.getDouble("unit_price");
                    order.addLine(new OrderLine(sku, qty, price));
                }
            }
        } catch (SQLException e) {
            System.out.println("Load Order Lines Error: " + e.getMessage());
        }
    }

    private Order mapOrderRow(ResultSet rs) throws SQLException {
        OrderStatus status;
        try {
            status = OrderStatus.valueOf(rs.getString("status").trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            status = OrderStatus.PENDING;
        }
        Timestamp ts = rs.getTimestamp("order_date");
        Order order = new Order(
                rs.getInt("order_id"),
                rs.getString("customer_name"),
                ts != null ? new Date(ts.getTime()) : new Date(),
                status
        );
        loadOrderLinesIntoOrder(order);
        order.setTotalAmount(rs.getDouble("total_amount"));
        order.setCancelReason(rs.getString("cancel_reason"));
        return order;
    }

    // كل طلبات عميل معين (الأحدث أولاً) مع سطورها وحالتها وسبب الإلغاء
    public List<Order> loadOrdersForCustomer(String customerName) {
        connect();
        List<Order> orders = new ArrayList<>();
        if (connection == null || customerName == null || customerName.isBlank()) {
            return orders;
        }
        String sql = "SELECT order_id, customer_name, order_date, status, total_amount, cancel_reason " +
                "FROM Orders WHERE LOWER(customer_name) = LOWER(?) ORDER BY order_id DESC";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, customerName.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    orders.add(mapOrderRow(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Load Orders For Customer Error: " + e.getMessage());
        }
        return orders;
    }

    // الطلبات بحالة معينة (الأقدم أولاً)
    public List<Order> loadOrdersByStatus(String status) {
        connect();
        List<Order> orders = new ArrayList<>();
        if (connection == null || status == null) {
            return orders;
        }
        String sql = "SELECT order_id, customer_name, order_date, status, total_amount, cancel_reason " +
                "FROM Orders WHERE UPPER(status) = ? ORDER BY order_id ASC";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status.trim().toUpperCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    orders.add(mapOrderRow(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Load Orders By Status Error: " + e.getMessage());
        }
        return orders;
    }

    // ترتيب الطلب في طابور الانتظار (1 = التالي في الدور)
    public int getQueuePosition(int orderId) {
        connect();
        if (connection == null || orderId <= 0) {
            return -1;
        }
        String sql = "SELECT COUNT(*) FROM Orders WHERE UPPER(status) = 'PENDING' AND order_id <= ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            System.out.println("Queue Position Error: " + e.getMessage());
        }
        return -1;
    }

    // إلغاء طلب معلّق مع تسجيل السبب (يعمل فقط على الطلبات PENDING)
    public boolean cancelOrder(int orderId, String reason) {
        connect();
        if (connection == null || orderId <= 0) {
            return false;
        }
        String sql = "UPDATE Orders SET status = 'CANCELLED', cancel_reason = ? " +
                "WHERE order_id = ? AND UPPER(status) = 'PENDING'";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, (reason == null || reason.isBlank()) ? null : reason.trim());
            ps.setInt(2, orderId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Cancel Order Error: " + e.getMessage());
            return false;
        }
    }

    public List<String> loadCustomerOrders(String customerName) {
        connect();
        List<String> summaryList = new ArrayList<>();
        if (connection == null || customerName == null || customerName.isBlank()) {
            return summaryList;
        }
        String sql = "SELECT order_id, order_date, status, total_amount " +
                "FROM Orders WHERE LOWER(customer_name) = LOWER(?) " +
                "ORDER BY order_id DESC";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, customerName.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("order_id");
                    Timestamp dt = rs.getTimestamp("order_date");
                    String status = rs.getString("status");
                    double total = rs.getDouble("total_amount");
                    String dateStr = (dt != null) ? dt.toString().substring(0, 16) : "";
                    summaryList.add(String.format(Locale.US,
                            "Order #%d | %s | %s | $%.2f", id, status, dateStr, total));
                }
            }
        } catch (SQLException e) {
            System.out.println("Load Customer Orders Error: " + e.getMessage());
        }
        return summaryList;
    }

    public Order loadOrderById(int orderId) {
        connect();
        if (connection == null || orderId <= 0) {
            return null;
        }
        String sql = "SELECT order_id, customer_name, order_date, status, total_amount, cancel_reason " +
                "FROM Orders WHERE order_id = ? LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Order order = mapOrderRow(rs);
                    order.calculateTotal();
                    return order;
                }
            }
        } catch (SQLException e) {
            System.out.println("Load Order By ID Error: " + e.getMessage());
        }
        return null;
    }

    public boolean updatePendingOrder(Order order) {
        connect();
        if (connection == null || order == null || order.getOrderId() <= 0) {
            return false;
        }
        String updateOrderSql = "UPDATE Orders SET customer_name = ?, status = 'PENDING', total_amount = ? WHERE order_id = ?";
        String deleteLinesSql = "DELETE FROM Order_Item WHERE order_id = ?";
        String itemLookupSql = "SELECT item_id FROM Item WHERE sku = ?";
        String insertLineSql = "INSERT INTO Order_Item (order_id, item_id, quantity, unit_price) VALUES (?, ?, ?, ?)";

        try {
            connection.setAutoCommit(false);

            try (PreparedStatement updPs = connection.prepareStatement(updateOrderSql)) {
                updPs.setString(1, order.getCustomerName());
                updPs.setDouble(2, order.calculateTotal());
                updPs.setInt(3, order.getOrderId());
                updPs.executeUpdate();
            }

            try (PreparedStatement delPs = connection.prepareStatement(deleteLinesSql)) {
                delPs.setInt(1, order.getOrderId());
                delPs.executeUpdate();
            }

            try (PreparedStatement lookupPs = connection.prepareStatement(itemLookupSql);
                 PreparedStatement linePs = connection.prepareStatement(insertLineSql)) {
                for (OrderLine line : order.getLines()) {
                    lookupPs.setString(1, line.getItemId());
                    try (ResultSet rs = lookupPs.executeQuery()) {
                        if (rs.next()) {
                            int dbItemId = rs.getInt("item_id");
                            linePs.setInt(1, order.getOrderId());
                            linePs.setInt(2, dbItemId);
                            linePs.setInt(3, line.getQuantity());
                            linePs.setDouble(4, line.getUnitPrice());
                            linePs.executeUpdate();
                        }
                    }
                }
            }

            connection.commit();
            return true;
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
            }
            System.out.println("Update Pending Order Error: " + e.getMessage());
            return false;
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
        }
    }

    public void saveSale(SaleRecord sale) {
        connect();
        if (connection == null) {
            return;
        }
        String updateOrderSql = "UPDATE Orders SET status = 'COMPLETED', total_amount = ? WHERE order_id = ?";
        String updateSaleSql = "UPDATE Sales SET sale_date = ?, total_amount = ? WHERE order_id = ?";
        String insertSaleSql = "INSERT INTO Sales (order_id, sale_date, total_amount) VALUES (?, ?, ?)";

        try {
            connection.setAutoCommit(false);

            try (PreparedStatement updPs = connection.prepareStatement(updateOrderSql)) {
                updPs.setDouble(1, sale.getTotal());
                updPs.setInt(2, sale.getOrderId());
                updPs.executeUpdate();
            }

            boolean updated;
            try (PreparedStatement salePs = connection.prepareStatement(updateSaleSql)) {
                salePs.setTimestamp(1, new Timestamp(sale.getDate().getTime()));
                salePs.setDouble(2, sale.getTotal());
                salePs.setInt(3, sale.getOrderId());
                updated = salePs.executeUpdate() > 0;
            }
            if (!updated) {
                try (PreparedStatement insPs = connection.prepareStatement(insertSaleSql)) {
                    insPs.setInt(1, sale.getOrderId());
                    insPs.setTimestamp(2, new Timestamp(sale.getDate().getTime()));
                    insPs.setDouble(3, sale.getTotal());
                    insPs.executeUpdate();
                }
            }

            connection.commit();
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
            }
            System.out.println("Save Sale Error: " + e.getMessage());
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
        }
    }

    public void logStockMovement(String sku, int changeQty, String movementType, String note) {
        connect();
        if (connection == null) {
            return;
        }
        String lookupSql = "SELECT item_id FROM Item WHERE sku = ?";
        String insertSql = "INSERT INTO Stock_Movement (item_id, change_qty, movement_type, note) VALUES (?, ?, ?, ?)";

        try (PreparedStatement lookupPs = connection.prepareStatement(lookupSql)) {
            lookupPs.setString(1, sku);
            try (ResultSet rs = lookupPs.executeQuery()) {
                if (rs.next()) {
                    int dbItemId = rs.getInt("item_id");
                    try (PreparedStatement insPs = connection.prepareStatement(insertSql)) {
                        insPs.setInt(1, dbItemId);
                        insPs.setInt(2, changeQty);
                        insPs.setString(3, movementType);
                        insPs.setString(4, note);
                        insPs.executeUpdate();
                    }
                }
            }
        } catch (SQLException e) {
            System.out.println("Log Stock Movement Error: " + e.getMessage());
        }
    }

    public List<String> getTopSellingProductsSummary(int limit) {
        connect();
        List<String> list = new ArrayList<>();
        if (connection == null) {
            return list;
        }
        String sql = "SELECT i.sku AS display_sku, i.name AS item_name, " +
                "SUM(oi.quantity) AS total_qty, SUM(oi.quantity * oi.unit_price) AS total_revenue " +
                "FROM Order_Item oi " +
                "JOIN Orders o ON oi.order_id = o.order_id " +
                "JOIN Item i ON oi.item_id = i.item_id " +
                "WHERE UPPER(o.status) = 'COMPLETED' " +
                "GROUP BY i.sku, i.name " +
                "ORDER BY total_qty DESC, total_revenue DESC " +
                "LIMIT ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                int rank = 1;
                while (rs.next()) {
                    String sku = rs.getString("display_sku");
                    String name = rs.getString("item_name");
                    int qty = rs.getInt("total_qty");
                    double rev = rs.getDouble("total_revenue");
                    list.add(String.format(Locale.US,
                            "#%d | %s (%s) — Sold: %d units | Revenue: $%.2f",
                            rank++, name, sku, qty, rev));
                }
            }
        } catch (SQLException e) {
            System.out.println("Top Selling Error: " + e.getMessage());
        }
        return list;
    }

    public List<String> getCustomerInvoicesList(String customerFilter) {
        connect();
        List<String> invoices = new ArrayList<>();
        if (connection == null) {
            return invoices;
        }
        boolean hasFilter = customerFilter != null && !customerFilter.trim().isEmpty()
                && !"All Customers".equalsIgnoreCase(customerFilter.trim());

        String sql = hasFilter
                ? "SELECT order_id, customer_name, order_date, status, total_amount " +
                  "FROM Orders WHERE LOWER(customer_name) LIKE LOWER(?) ORDER BY order_id DESC"
                : "SELECT order_id, customer_name, order_date, status, total_amount " +
                  "FROM Orders ORDER BY order_id DESC";

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            if (hasFilter) {
                ps.setString(1, "%" + customerFilter.trim() + "%");
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("order_id");
                    String cust = rs.getString("customer_name");
                    Timestamp dt = rs.getTimestamp("order_date");
                    String status = rs.getString("status");
                    double total = rs.getDouble("total_amount");
                    String dateStr = (dt != null) ? dt.toString().substring(0, 16) : "";
                    invoices.add(String.format(Locale.US,
                            "INV-#%d | %s | %s | %s | $%.2f",
                            id, cust, status, dateStr, total));
                }
            }
        } catch (SQLException e) {
            System.out.println("Invoices List Error: " + e.getMessage());
        }
        return invoices;
    }

    public String buildInvoiceDetails(int orderId) {
        connect();
        if (connection == null || orderId <= 0) {
            return "Select an invoice to view its full details.";
        }
        StringBuilder sb = new StringBuilder();
        String orderSql = "SELECT order_id, customer_name, order_date, status, total_amount " +
                "FROM Orders WHERE order_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(orderSql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return "Invoice #" + orderId + " not found.";
                }
                String cust = rs.getString("customer_name");
                Timestamp dt = rs.getTimestamp("order_date");
                String status = rs.getString("status");
                String dateStr = (dt != null) ? dt.toString().substring(0, 16) : "N/A";

                sb.append("========================================\n");
                sb.append("            CUSTOMER INVOICE            \n");
                sb.append("========================================\n");
                sb.append("Invoice No : INV-#").append(orderId).append("\n");
                sb.append("Customer   : ").append(cust).append("\n");
                sb.append("Date       : ").append(dateStr).append("\n");
                sb.append("Status     : ").append(status).append("\n");
                sb.append("----------------------------------------\n");
                sb.append("Items:\n");
            }
        } catch (SQLException e) {
            return "Error loading invoice header: " + e.getMessage();
        }

        String itemsSql = "SELECT i.sku AS display_sku, i.name AS item_name, oi.quantity, oi.unit_price " +
                "FROM Order_Item oi JOIN Item i ON oi.item_id = i.item_id " +
                "WHERE oi.order_id = ? ORDER BY oi.order_item_id";
        try (PreparedStatement ps = connection.prepareStatement(itemsSql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                boolean anyLine = false;
                while (rs.next()) {
                    anyLine = true;
                    String sku = rs.getString("display_sku");
                    String name = rs.getString("item_name");
                    int qty = rs.getInt("quantity");
                    double price = rs.getDouble("unit_price");
                    double sub = qty * price;
                    sb.append(String.format(Locale.US, " • %s (%s)%n   %d x $%.2f = $%.2f%n",
                            name, sku, qty, price, sub));
                }
                if (!anyLine) {
                    sb.append(" (No line items recorded)\n");
                }
            }
        } catch (SQLException e) {
            sb.append(" (Items unavailable: ").append(e.getMessage()).append(")\n");
        }

        String totalSql = "SELECT total_amount FROM Orders WHERE order_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(totalSql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    sb.append("----------------------------------------\n");
                    sb.append(String.format(Locale.US, "GRAND TOTAL: $%.2f%n", rs.getDouble("total_amount")));
                    sb.append("========================================");
                }
            }
        } catch (SQLException ignored) {
        }
        return sb.toString();
    }

    public String getStoreQuickKpis() {
        connect();
        if (connection == null) {
            return "Revenue: $0.00 | Completed: 0 | Pending: 0";
        }
        double revenue = 0.0;
        int completed = 0;
        int pending = 0;

        String sql = "SELECT UPPER(status) AS st, COUNT(*) AS cnt, COALESCE(SUM(total_amount), 0) AS amt " +
                "FROM Orders GROUP BY UPPER(status)";
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                String status = rs.getString("st");
                int cnt = rs.getInt("cnt");
                double amt = rs.getDouble("amt");
                if ("COMPLETED".equals(status)) {
                    completed = cnt;
                    revenue = amt;
                } else if ("PENDING".equals(status)) {
                    pending = cnt;
                }
            }
        } catch (SQLException e) {
            System.out.println("KPI Error: " + e.getMessage());
        }
        return String.format(Locale.US, "Revenue: $%.2f | Completed: %d | Pending: %d",
                revenue, completed, pending);
    }

    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            System.out.println("Close DB Error: " + e.getMessage());
        }
    }
}
