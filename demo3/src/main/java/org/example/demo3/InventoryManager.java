package org.example.demo3;

import java.util.*;

public class InventoryManager {
    private final Map<String, Item> items = new HashMap<>();
    private final OrderQueue orderQueue = new OrderQueue();
    private final DatabaseManager db;
    private int tempOrderSeq = 1;

    public InventoryManager(DatabaseManager db) {
        this.db = db;
        loadFromDB();
    }

    public boolean addItem(Item item) {
        if (item == null || item.getItemId() == null || item.getItemId().isBlank()) {
            return false;
        }
        items.put(item.getItemId().trim(), item);
        db.saveItem(item);
        db.logStockMovement(item.getItemId().trim(), item.getQuantity(), "IN", "Initial/Added stock");
        return true;
    }

    public boolean removeItem(String itemId) {
        if (itemId == null) {
            return false;
        }
        Item removed = items.remove(itemId.trim());
        if (removed != null) {
            db.deleteItem(itemId.trim());
            return true;
        }
        return false;
    }

    public Item getItem(String itemId) {
        if (itemId == null) {
            return null;
        }
        return items.get(itemId.trim());
    }

    public void updateStock(String id, int qty) {
        Item item = getItem(id);
        if (item == null) {
            return;
        }
        int oldQty = item.getQuantity();
        item.setQuantity(qty);
        int diff = qty - oldQty;
        db.saveItem(item);
        if (diff != 0) {
            db.logStockMovement(item.getItemId(), diff, "ADJUST", "Manual stock update");
        }
    }

    public int fulfillPendingOrders() {
        if (db == null) {
            System.out.println("Pending check skipped: db is null");
            return 0;
        }
        int fulfilledCount = 0;
        List<Order> pendingList = db.loadPendingOrders();
        System.out.println("Found pending orders count: " + pendingList.size());

        for (Order pending : pendingList) {
            System.out.println("Checking Order #" + pending.getOrderId() + " | lines count: " + pending.getLines().size());
            if (pending.getLines().isEmpty()) {
                continue;
            }
            if (!hasEnoughStock(pending)) {
                System.out.println("Order #" + pending.getOrderId() + " still does not have enough stock.");
                continue;
            }

            pending.setStatus(OrderStatus.PROCESSING);
            double total = pending.calculateTotal();
            db.updateOrderStatus(pending.getOrderId(), OrderStatus.PROCESSING, total);

            for (OrderLine line : pending.getLines()) {
                Item item = getItem(line.getItemId());
                if (item != null) {
                    item.decreaseStock(line.getQuantity());
                    db.saveItem(item);
                    db.logStockMovement(
                            item.getItemId(),
                            -line.getQuantity(),
                            "OUT",
                            "Auto-fulfilled Pending Order #" + pending.getOrderId()
                    );
                }
            }

            pending.setStatus(OrderStatus.COMPLETED);
            db.updateOrderStatus(pending.getOrderId(), OrderStatus.COMPLETED, total);
            SaleRecord record = new SaleRecord(0, pending.getOrderId(), new Date(), total);
            db.saveSale(record);
            System.out.println("Order #" + pending.getOrderId() + " fulfilled -> COMPLETED");
            fulfilledCount++;
        }

        return fulfilledCount;
    }

    public List<Item> searchByName(String name) {
        List<Item> result = new ArrayList<>();
        if (name == null || name.isBlank()) {
            result.addAll(items.values());
            return result;
        }
        String q = name.trim().toLowerCase();
        for (Item item : items.values()) {
            if (item.getName().toLowerCase().contains(q) || item.getItemId().toLowerCase().contains(q)) {
                result.add(item);
            }
        }
        return result;
    }

    public boolean hasEnoughStock(Order order) {
        if (order == null || order.getLines().isEmpty()) {
            return false;
        }
        for (OrderLine line : order.getLines()) {
            Item item = getItem(line.getItemId());
            if (item == null || item.getQuantity() < line.getQuantity()) {
                return false;
            }
        }
        return true;
    }

    // حفظ طلب بحالة PENDING بدون خصم من المخزون (قبل تأكيد الشراء أو عند نقص المخزون)
    public Order createPendingOrder(Order order) {
        if (order == null || order.getLines().isEmpty()) {
            return null;
        }
        order.setStatus(OrderStatus.PENDING);
        order.calculateTotal();
        int savedId = db.saveOrder(order);
        Order persistedOrder = new Order(
                savedId > 0 ? savedId : tempOrderSeq++,
                order.getCustomerName(),
                order.getOrderDate(),
                OrderStatus.PENDING
        );
        for (OrderLine line : order.getLines()) {
            persistedOrder.addLine(line);
        }
        return persistedOrder;
    }

    // تأكيد طلب العميل وإتمام الشراء فوراً إذا كان المخزون متاحاً بدون انتظار موافقة الـ Owner
    public SaleRecord confirmAndCheckoutOrder(Order order) {
        if (order == null || order.getLines().isEmpty()) {
            return null;
        }

        order.calculateTotal();

        if (!hasEnoughStock(order)) {
            order.setStatus(OrderStatus.PENDING);
            if (order.getOrderId() > 0) {
                db.updateOrderStatus(order.getOrderId(), OrderStatus.PENDING, order.getTotalAmount());
            }
            return null;
        }

        int orderId = order.getOrderId();
        if (orderId <= 0) {
            order.setStatus(OrderStatus.PROCESSING);
            int savedId = db.saveOrder(order);
            orderId = savedId > 0 ? savedId : tempOrderSeq++;
        } else {
            order.setStatus(OrderStatus.PROCESSING);
            db.updateOrderStatus(orderId, OrderStatus.PROCESSING, order.getTotalAmount());
        }

        for (OrderLine line : order.getLines()) {
            Item item = getItem(line.getItemId());
            item.decreaseStock(line.getQuantity());
            db.saveItem(item);
            db.logStockMovement(item.getItemId(), -line.getQuantity(), "OUT", "Customer Order #" + orderId);
        }

        order.setStatus(OrderStatus.COMPLETED);
        SaleRecord record = new SaleRecord(0, orderId, new Date(), order.calculateTotal());
        db.saveSale(record);
        return record;
    }

    public void placeOrder(Order order) {
        if (order == null || order.getLines().isEmpty()) {
            return;
        }
        Order pending = createPendingOrder(order);
        if (pending != null) {
            orderQueue.enqueue(pending);
        }
    }

    // يعيد بناء الطابور من الطلبات المعلقة في الداتابيز بترتيب الوصول (الأقدم أولاً = FIFO)
    public void reloadQueueFromDB() {
        orderQueue.clear();
        for (Order pending : db.loadPendingOrders()) {
            orderQueue.enqueue(pending);
        }
    }

    // ينفّذ الطلب الموجود في مقدمة الطابور فقط. لو المخزون لا يكفي يبقى الطلب في مكانه (FIFO محفوظ)
    public SaleRecord processNextOrder() {
        while (!orderQueue.isEmpty()) {
            Order head = orderQueue.peek();
            Order fresh = db.loadOrderById(head.getOrderId());

            if (fresh == null || fresh.getStatus() != OrderStatus.PENDING) {
                orderQueue.dequeue();
                continue;
            }

            if (!hasEnoughStock(fresh)) {
                return null;
            }

            orderQueue.dequeue();
            fresh.setStatus(OrderStatus.PROCESSING);
            db.updateOrderStatus(fresh.getOrderId(), OrderStatus.PROCESSING, fresh.calculateTotal());

            for (OrderLine line : fresh.getLines()) {
                Item item = getItem(line.getItemId());
                item.decreaseStock(line.getQuantity());
                db.saveItem(item);
                db.logStockMovement(item.getItemId(), -line.getQuantity(), "OUT", "Queue Order #" + fresh.getOrderId());
            }

            fresh.setStatus(OrderStatus.COMPLETED);
            SaleRecord record = new SaleRecord(0, fresh.getOrderId(), new Date(), fresh.calculateTotal());
            db.saveSale(record);
            return record;
        }
        return null;
    }

    // العميل يرسل الطلب: يتحفظ PENDING (أو يتحدّث لو كان معلّقاً من قبل) وينتظر قبول الـ owner
    public Order submitOrder(Order order) {
        if (order == null || order.getLines().isEmpty()) {
            return null;
        }
        order.setStatus(OrderStatus.PENDING);
        order.calculateTotal();
        if (order.getOrderId() > 0) {
            return db.updatePendingOrder(order) ? order : null;
        }
        return createPendingOrder(order);
    }

    // الـ owner يقبل الطلب الأول في الطابور: يتأكد من المخزون، يخصمه، وتتحول الحالة إلى PROCESSING
    public Order acceptNextOrder() {
        loadFromDB();
        while (!orderQueue.isEmpty()) {
            Order head = orderQueue.peek();
            Order fresh = db.loadOrderById(head.getOrderId());

            if (fresh == null || fresh.getStatus() != OrderStatus.PENDING) {
                orderQueue.dequeue();
                continue;
            }

            if (!hasEnoughStock(fresh)) {
                return null;
            }

            orderQueue.dequeue();
            fresh.setStatus(OrderStatus.PROCESSING);
            db.updateOrderStatus(fresh.getOrderId(), OrderStatus.PROCESSING, fresh.calculateTotal());

            for (OrderLine line : fresh.getLines()) {
                Item item = getItem(line.getItemId());
                item.decreaseStock(line.getQuantity());
                db.saveItem(item);
                db.logStockMovement(item.getItemId(), -line.getQuantity(), "OUT", "Accepted Order #" + fresh.getOrderId());
            }
            return fresh;
        }
        return null;
    }

    // الـ owner يكمّل الطلب (PROCESSING -> COMPLETED) ويتسجل في المبيعات
    public SaleRecord completeOrder(int orderId) {
        Order order = db.loadOrderById(orderId);
        if (order == null || order.getStatus() != OrderStatus.PROCESSING) {
            return null;
        }
        order.setStatus(OrderStatus.COMPLETED);
        SaleRecord record = new SaleRecord(0, orderId, new Date(), order.calculateTotal());
        db.saveSale(record);
        return record;
    }

    public List<Order> getProcessingOrders() {
        return db.loadOrdersByStatus("PROCESSING");
    }

    // يرفض الطلب الموجود في مقدمة الطابور ويسجّل السبب ليظهر للعميل
    public Order cancelNextOrder(String reason) {
        Order head = orderQueue.dequeue();
        if (head == null) {
            return null;
        }
        db.cancelOrder(head.getOrderId(), reason);
        return head;
    }

    public List<Item> getLowStockItems() {
        List<Item> low = new ArrayList<>();
        for (Item item : items.values()) {
            if (item.isLowStock()) {
                low.add(item);
            }
        }
        return low;
    }

    public void loadFromDB() {
        items.clear();
        for (Item item : db.loadItems()) {
            items.put(item.getItemId(), item);
        }
    }

    public void saveToDB() {
        for (Item item : items.values()) {
            db.saveItem(item);
        }
    }

    public List<Item> getAllItems() {
        return new ArrayList<>(items.values());
    }

    public OrderQueue getOrderQueue() {
        return orderQueue;
    }
}
