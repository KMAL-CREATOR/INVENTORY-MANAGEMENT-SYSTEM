-- Sample data loaded automatically the first time the embedded database is created.
-- One statement per line group, separated by semicolons.

-- Category (4 rows)
INSERT INTO Category (category_id, name, description) VALUES (2, 'Electronics', 'Devices, gadgets, and accessories');
INSERT INTO Category (category_id, name, description) VALUES (3, 'Furniture', 'Home and office furniture items');
INSERT INTO Category (category_id, name, description) VALUES (4, 'Perfumes', 'Fragrances and body mists');
INSERT INTO Category (category_id, name, description) VALUES (5, 'Make up', 'Cosmetics and beauty products');

-- Item (9 rows)
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (1, '101', 'phone', 2, 15000.00, 2, 1);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (3, 'ELC-101', 'Wireless Headphones', 2, 65.00, 14, 4);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (4, 'ELC-102', 'Mechanical Keyboard', 2, 85.00, 5, 3);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (5, 'FRN-201', 'Ergonomic Office Chair', 3, 180.00, 6, 2);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (6, 'FRN-202', 'Wooden Study Desk', 3, 240.00, 4, 2);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (7, 'PRF-301', 'Oud Royal Eau de Parfum', 4, 95.00, 12, 3);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (8, 'PRF-302', 'Vanilla Amber Mist', 4, 45.00, 18, 5);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (9, 'MKP-401', 'Matte Velvet Lipstick', 5, 22.00, 21, 6);
INSERT INTO Item (item_id, sku, name, category_id, price, quantity, reorder_level) VALUES (10, 'MKP-402', 'Longwear Foundation', 5, 38.00, 8, 3);

-- Users (3 rows)
INSERT INTO Users (user_id, username, full_name, phone, role, created_at) VALUES (1, 'owner', 'owner', '0000', 'OWNER', '2026-11-25 22:51:15');
INSERT INTO Users (user_id, username, full_name, phone, role, created_at) VALUES (3, 'yasser', 'yasser ahmed', '+0247891467', 'CUSTOMER', '2026-11-25 23:00:40');
INSERT INTO Users (user_id, username, full_name, phone, role, created_at) VALUES (4, 'ahmed', 'ahmed mohamed', '202', 'CUSTOMER', '2026-11-25 23:04:07');

-- Orders (7 rows)
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (1, 'ahmed mohamed', '2026-11-25 23:04:28', 'COMPLETED', 180000.00);
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (2, 'yasser ahmed', '2026-11-25 23:52:18', 'COMPLETED', 1275.00);
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (3, 'ahmed mohamed', '2026-11-28 00:18:48', 'COMPLETED', 65.00);
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (4, 'ahmed mohamed', '2026-11-28 00:23:19', 'PENDING', 45.00);
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (5, 'ahmed mohamed', '2026-11-28 00:30:15', 'COMPLETED', 45.00);
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (6, 'ahmed mohamed', '2026-11-28 00:34:00', 'COMPLETED', 45.00);
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (7, 'ahmed mohamed', '2026-11-28 00:41:13', 'COMPLETED', 88.00);

-- Order_Item (7 rows)
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (1, 1, 1, 12, 15000.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (2, 2, 4, 15, 85.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (3, 3, 3, 1, 65.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (4, 4, 8, 1, 45.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (5, 5, 8, 1, 45.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (7, 6, 8, 1, 45.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (8, 7, 9, 4, 22.00);

-- Sales (6 rows)
INSERT INTO Sales (sale_id, order_id, sale_date, total_amount) VALUES (1, 1, '2026-11-25 23:04:28', 180000.00);
INSERT INTO Sales (sale_id, order_id, sale_date, total_amount) VALUES (2, 2, '2026-11-26 00:15:20', 1275.00);
INSERT INTO Sales (sale_id, order_id, sale_date, total_amount) VALUES (3, 3, '2026-11-28 00:19:10', 65.00);
INSERT INTO Sales (sale_id, order_id, sale_date, total_amount) VALUES (4, 5, '2026-11-28 00:30:46', 45.00);
INSERT INTO Sales (sale_id, order_id, sale_date, total_amount) VALUES (5, 6, '2026-11-28 00:34:21', 45.00);
INSERT INTO Sales (sale_id, order_id, sale_date, total_amount) VALUES (6, 7, '2026-11-28 00:41:15', 88.00);

-- Stock_Movement (11 rows)
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (1, 1, 14, 'IN', '2026-11-26 01:03:04', 'Initial/Added stock');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (2, 1, -12, 'OUT', '2026-11-26 01:04:28', 'Customer Order #1');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (3, 4, 12, 'IN', '2026-11-26 01:43:26', 'Initial/Added stock');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (4, 4, 10, 'IN', '2026-11-26 01:53:36', 'Initial/Added stock');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (5, 4, 18, 'IN', '2026-11-26 01:53:43', 'Initial/Added stock');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (6, 4, 20, 'IN', '2026-11-26 02:15:19', 'Initial/Added stock');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (7, 4, -15, 'OUT', '2026-11-26 02:15:19', 'Auto-fulfilled Pending Order #2');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (8, 3, -1, 'OUT', '2026-11-28 02:19:09', 'Customer Order #3');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (9, 8, -1, 'OUT', '2026-11-28 02:30:45', 'Customer Order #5');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (10, 8, -1, 'OUT', '2026-11-28 02:34:21', 'Customer Order #6');
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (11, 9, -4, 'OUT', '2026-11-28 02:41:14', 'Customer Order #7');

-- Demo orders: one in progress, one cancelled with a reason, one more waiting in the queue
UPDATE Item SET quantity = 11 WHERE item_id = 7;
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (8, 'ahmed mohamed', CURRENT_TIMESTAMP, 'PROCESSING', 95.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (9, 8, 7, 1, 95.00);
INSERT INTO Stock_Movement (movement_id, item_id, change_qty, movement_type, movement_date, note) VALUES (12, 7, -1, 'OUT', CURRENT_TIMESTAMP, 'Accepted Order #8');
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount, cancel_reason) VALUES (9, 'ahmed mohamed', CURRENT_TIMESTAMP, 'CANCELLED', 240.00, 'Out of stock when the store reviewed the order.');
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (10, 9, 6, 1, 240.00);
INSERT INTO Orders (order_id, customer_name, order_date, status, total_amount) VALUES (10, 'yasser ahmed', CURRENT_TIMESTAMP, 'PENDING', 76.00);
INSERT INTO Order_Item (order_item_id, order_id, item_id, quantity, unit_price) VALUES (11, 10, 10, 2, 38.00);
