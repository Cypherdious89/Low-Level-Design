package RestaurantSystem;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Restaurant & Order Management System
 * * This file contains the complete Low-Level Design (LLD) implementation in
 * Java.
 * It includes:
 * 1. Enums (OrderStatus, PaymentStatus)
 * 2. Models (MenuItem, Order, etc.)
 * 3. Services (Inventory, Kitchen, Order, Payment)
 * 4. Main Controller (Facade)
 */

public class RestaurantSystem {

    // ==========================================
    // 1. ENUMS & CONSTANTS
    // ==========================================

    public enum OrderStatus {
        CREATED, // Order placed, payment confirmed
        PREPARING, // Kitchen is working on it
        READY, // Ready for pickup
        COMPLETED, // Customer received order
        CANCELLED // System or user cancelled
    }

    public enum PaymentStatus {
        PENDING,
        PAID,
        FAILED
    }

    // ==========================================
    // 2. DATA MODELS (POJOs)
    // ==========================================

    public static class MenuItem {
        private final int id;
        private final String name;
        private final String description;
        private final BigDecimal price;

        public MenuItem(int id, String name, String description, double price) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.price = BigDecimal.valueOf(price);
        }

        public int getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public BigDecimal getPrice() {
            return price;
        }

        @Override
        public String toString() {
            return String.format("%s ($%.2f)", name, price);
        }
    }

    public static class OrderItem {
        private final MenuItem menuItem;
        private final int quantity;
        private final String customizations;

        public OrderItem(MenuItem menuItem, int quantity, String customizations) {
            this.menuItem = menuItem;
            this.quantity = quantity;
            this.customizations = customizations;
        }

        public MenuItem getMenuItem() {
            return menuItem;
        }

        public int getQuantity() {
            return quantity;
        }

        public BigDecimal getSubtotal() {
            return menuItem.getPrice().multiply(BigDecimal.valueOf(quantity));
        }
    }

    public static class Order {
        private final String orderId;
        private final String customerName;
        private final List<OrderItem> items;
        private OrderStatus status;
        private PaymentStatus paymentStatus;
        private final LocalDateTime createdAt;

        public Order(String customerName, List<OrderItem> items) {
            this.orderId = UUID.randomUUID().toString().substring(0, 8);
            this.customerName = customerName;
            this.items = items;
            this.status = OrderStatus.CREATED;
            this.paymentStatus = PaymentStatus.PENDING;
            this.createdAt = LocalDateTime.now();
        }

        public String getOrderId() {
            return orderId;
        }

        public List<OrderItem> getItems() {
            return items;
        }

        public OrderStatus getStatus() {
            return status;
        }

        public void setStatus(OrderStatus status) {
            this.status = status;
        }

        public void setPaymentStatus(PaymentStatus status) {
            this.paymentStatus = status;
        }

        public BigDecimal getTotalAmount() {
            return items.stream()
                    .map(OrderItem::getSubtotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        @Override
        public String toString() {
            return String.format("Order[%s] for %s | Status: %s | Total: $%.2f",
                    orderId, customerName, status, getTotalAmount());
        }
    }

    // ==========================================
    // 3. SERVICES (Business Logic)
    // ==========================================

    /**
     * InventoryService
     * Manages stock levels. Uses ReentrantLock for thread safety to prevent
     * race conditions (e.g., overselling).
     */
    public static class InventoryService {
        private final Map<Integer, Integer> stockMap = new ConcurrentHashMap<>();
        private final ReentrantLock lock = new ReentrantLock();

        public void setInventory(int itemId, int quantity) {
            stockMap.put(itemId, quantity);
        }

        public int getStock(int itemId) {
            return stockMap.getOrDefault(itemId, 0);
        }

        /**
         * Atomically checks and reserves stock.
         * Returns true if successful, false if insufficient stock.
         */
        public boolean checkAndReserveStock(List<OrderItem> items) {
            lock.lock();
            try {
                // 1. Check phase
                for (OrderItem item : items) {
                    int currentStock = getStock(item.getMenuItem().getId());
                    if (currentStock < item.getQuantity()) {
                        System.out.println("LOG: Insufficient stock for " + item.getMenuItem().getName());
                        return false;
                    }
                }

                // 2. Reserve/Deduct phase
                for (OrderItem item : items) {
                    int itemId = item.getMenuItem().getId();
                    stockMap.put(itemId, getStock(itemId) - item.getQuantity());
                }
                return true;
            } finally {
                lock.unlock();
            }
        }

        /**
         * Reverts stock deduction (e.g., if payment fails).
         */
        public void releaseStock(List<OrderItem> items) {
            lock.lock();
            try {
                for (OrderItem item : items) {
                    int itemId = item.getMenuItem().getId();
                    stockMap.put(itemId, getStock(itemId) + item.getQuantity());
                }
            } finally {
                lock.unlock();
            }
        }
    }

    /**
     * PaymentService
     * Mock implementation of a payment gateway.
     */
    public static class PaymentService {
        public boolean processPayment(String orderId, BigDecimal amount) {
            System.out.println("PAYMENT: Processing $" + amount + " for Order " + orderId + "...");
            // Simulate 90% success rate
            return Math.random() < 0.9;
        }
    }

    /**
     * KitchenService
     * Manages the order lifecycle from CREATED to COMPLETED.
     */
    public static class KitchenService {
        private final Queue<Order> preparationQueue = new ConcurrentLinkedQueue<>();

        public void addToQueue(Order order) {
            preparationQueue.add(order);
            System.out.println("KITCHEN: Received Order " + order.getOrderId());
        }

        public void processNextOrder() {
            Order order = preparationQueue.poll();
            if (order == null) {
                System.out.println("KITCHEN: No orders to process.");
                return;
            }

            // Simulate lifecycle
            updateStatus(order, OrderStatus.PREPARING);
            simulateTime();
            updateStatus(order, OrderStatus.READY);
            simulateTime();
            updateStatus(order, OrderStatus.COMPLETED);
        }

        private void updateStatus(Order order, OrderStatus newStatus) {
            order.setStatus(newStatus);
            System.out.println("KITCHEN: Order " + order.getOrderId() + " is now " + newStatus);
        }

        private void simulateTime() {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // ==========================================
    // 4. FACADE (System Controller)
    // ==========================================

    public static class RestaurantManagementFacade {
        private final Map<Integer, MenuItem> menu = new HashMap<>();
        private final InventoryService inventoryService = new InventoryService();
        private final PaymentService paymentService = new PaymentService();
        private final KitchenService kitchenService = new KitchenService();
        private final Map<String, Order> orderHistory = new ConcurrentHashMap<>();

        // --- Admin Functions ---
        public void addMenuItem(int id, String name, double price, int initialStock) {
            MenuItem item = new MenuItem(id, name, "Delicious " + name, price);
            menu.put(id, item);
            inventoryService.setInventory(id, initialStock);
        }

        // --- Customer Functions ---

        /** Requirement 1: Browse Menu with Availability */
        public void displayMenu() {
            System.out.println("\n--- MENU ---");
            for (MenuItem item : menu.values()) {
                int stock = inventoryService.getStock(item.getId());
                if (stock > 0) {
                    System.out.println(item + " | Available: " + stock);
                } else {
                    System.out.println(item.getName() + " | [SOLD OUT]");
                }
            }
            System.out.println("------------");
        }

        /** Requirements 2, 3 & 4: Create Order, Process Payment, Update Status */
        public Order placeOrder(String customerName, List<Pair<Integer, Integer>> itemRequests) {
            List<OrderItem> orderItems = new ArrayList<>();

            // 1. Build Order Items
            for (Pair<Integer, Integer> req : itemRequests) {
                MenuItem item = menu.get(req.key);
                if (item == null) {
                    System.out.println("ERROR: Invalid Menu Item ID " + req.key);
                    return null;
                }
                orderItems.add(new OrderItem(item, req.value, "Standard"));
            }

            // 2. Check & Reserve Inventory (Thread-Safe)
            if (!inventoryService.checkAndReserveStock(orderItems)) {
                System.out.println("ORDER FAILED: Some items are out of stock.");
                return null;
            }

            // 3. Create Order
            Order order = new Order(customerName, orderItems);

            // 4. Process Payment
            boolean paymentSuccess = paymentService.processPayment(order.getOrderId(), order.getTotalAmount());

            if (paymentSuccess) {
                order.setPaymentStatus(PaymentStatus.PAID);
                orderHistory.put(order.getOrderId(), order);

                // 5. Send to Kitchen
                kitchenService.addToQueue(order);
                System.out.println("SUCCESS: Order " + order.getOrderId() + " placed for " + customerName);
                return order;
            } else {
                order.setPaymentStatus(PaymentStatus.FAILED);
                order.setStatus(OrderStatus.CANCELLED);

                // Rollback Inventory
                inventoryService.releaseStock(orderItems);
                System.out.println("ORDER FAILED: Payment declined.");
                return null;
            }
        }

        public KitchenService getKitchenService() {
            return kitchenService;
        }
    }

    // Helper class for simple tuples
    public static class Pair<K, V> {
        public final K key;
        public final V value;

        public Pair(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    // ==========================================
    // 5. DRIVER CODE
    // ==========================================

    public static void main(String[] args) {
        RestaurantManagementFacade system = new RestaurantManagementFacade();

        // 1. Initialize System
        system.addMenuItem(1, "Burger", 5.99, 10);
        system.addMenuItem(2, "Pizza", 8.99, 2); // Low stock
        system.addMenuItem(3, "Soda", 1.99, 50);

        // 2. Display Menu
        system.displayMenu();

        // 3. Place Valid Order
        List<Pair<Integer, Integer>> order1Items = new ArrayList<>();
        order1Items.add(new Pair<>(1, 2)); // 2 Burgers
        order1Items.add(new Pair<>(3, 1)); // 1 Soda
        system.placeOrder("Alice", order1Items);

        // 4. Place Order that drains stock (Buying remaining 2 pizzas)
        List<Pair<Integer, Integer>> order2Items = new ArrayList<>();
        order2Items.add(new Pair<>(2, 2)); // 2 Pizzas
        system.placeOrder("Bob", order2Items);

        // 5. Place Invalid Order (Out of stock pizza)
        List<Pair<Integer, Integer>> order3Items = new ArrayList<>();
        order3Items.add(new Pair<>(2, 1)); // 1 Pizza (None left)
        system.placeOrder("Charlie", order3Items);

        // 6. Simulate Kitchen Processing
        System.out.println("\n--- KITCHEN PROCESSING ---");
        system.getKitchenService().processNextOrder(); // Process Alice
        system.getKitchenService().processNextOrder(); // Process Bob

        // 7. Verify Menu Updates
        system.displayMenu();
    }
}