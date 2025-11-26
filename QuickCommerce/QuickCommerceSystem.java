package QuickCommerce;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * QUICK COMMERCE DELIVERY SERVICE SYSTEM
 * * This single file contains the complete Low-Level Design implementation
 * including:
 * 1. Domain Entities (User, Order, Rider, DarkStore)
 * 2. Enums (Status flags)
 * 3. Service Interfaces (Inventory, Logistics, Payment)
 * 4. Concrete Implementations (Logic for locking stock, assigning riders)
 * 5. Main Simulation Driver
 */
public class QuickCommerceSystem {

    // ==========================================
    // 1. ENUMS
    // ==========================================
    public enum OrderStatus {
        CREATED, PAYMENT_PENDING, CONFIRMED, PACKING, DISPATCHED, DELIVERED, CANCELLED
    }

    public enum RiderStatus {
        IDLE, BUSY, OFFLINE
    }

    public enum DeliveryStatus {
        SEARCHING, ASSIGNED, PICKED_UP, ON_WAY, COMPLETED
    }

    // ==========================================
    // 2. DOMAIN ENTITIES & POJOs
    // ==========================================

    // Represents a Geo-Coordinate
    public static class Location {
        double lat;
        double lon;

        public Location(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
        }

        // Simple Euclidean distance (approximate for demo)
        public double distanceTo(Location other) {
            return Math.sqrt(Math.pow(this.lat - other.lat, 2) + Math.pow(this.lon - other.lon, 2));
        }

        @Override
        public String toString() {
            return String.format("[%.4f, %.4f]", lat, lon);
        }
    }

    public static class User {
        String id;
        String name;
        Location location;

        public User(String id, String name, Location location) {
            this.id = id;
            this.name = name;
            this.location = location;
        }
    }

    public static class Product {
        String sku;
        String name;
        BigDecimal price;

        public Product(String sku, String name, double price) {
            this.sku = sku;
            this.name = name;
            this.price = BigDecimal.valueOf(price);
        }
    }

    public static class OrderItem {
        String sku;
        int quantity;

        public OrderItem(String sku, int quantity) {
            this.sku = sku;
            this.quantity = quantity;
        }
    }

    public static class Order {
        String orderId;
        String userId;
        String storeId;
        List<OrderItem> items;
        OrderStatus status;
        String assignedRiderId;
        BigDecimal totalAmount;

        public Order(String userId, String storeId, List<OrderItem> items) {
            this.orderId = UUID.randomUUID().toString();
            this.userId = userId;
            this.storeId = storeId;
            this.items = items;
            this.status = OrderStatus.CREATED;
        }
    }

    public static class DarkStore {
        String id;
        String name;
        Location location;
        double serviceRadiusKm; // Simple circular geofence for demo

        public DarkStore(String id, String name, Location location, double radius) {
            this.id = id;
            this.name = name;
            this.location = location;
            this.serviceRadiusKm = radius;
        }

        public boolean isServiceable(Location userLoc) {
            // Rough conversion: 1 degree lat ~= 111km.
            // For simplicity, we stick to abstract distance units.
            return location.distanceTo(userLoc) <= serviceRadiusKm;
        }
    }

    public static class Rider {
        String id;
        String name;
        RiderStatus status;
        Location currentLocation;

        public Rider(String id, String name, Location location) {
            this.id = id;
            this.name = name;
            this.currentLocation = location;
            this.status = RiderStatus.IDLE;
        }
    }

    // ==========================================
    // 3. SERVICE INTERFACES
    // ==========================================

    interface InventoryService {
        boolean checkStock(String storeId, List<OrderItem> items);

        String reserveStock(String storeId, List<OrderItem> items); // Returns reservationId

        void commitStock(String storeId, String reservationId);

        void releaseStock(String storeId, String reservationId);
    }

    interface LogisticsService {
        DarkStore findNearestStore(Location userLocation);

        Rider assignRider(Order order, Location storeLocation);
    }

    interface PaymentService {
        boolean processPayment(Order order);
    }

    // ==========================================
    // 4. SERVICE IMPLEMENTATIONS (Mocking DBs)
    // ==========================================

    /**
     * Mocks Redis/DB Inventory.
     * Uses nested Map: StoreID -> SKU -> Quantity
     */
    static class InventoryServiceImpl implements InventoryService {
        // Mock DB: Map<StoreId, Map<SKU, Quantity>>
        private Map<String, Map<String, Integer>> inventoryDb = new ConcurrentHashMap<>();
        // Mock Redis Locks: Map<ReservationId, List<OrderItem>>
        private Map<String, List<OrderItem>> reservedStock = new ConcurrentHashMap<>();

        public void addStock(String storeId, String sku, int qty) {
            inventoryDb.putIfAbsent(storeId, new ConcurrentHashMap<>());
            inventoryDb.get(storeId).put(sku, qty);
        }

        @Override
        public boolean checkStock(String storeId, List<OrderItem> items) {
            Map<String, Integer> storeStock = inventoryDb.get(storeId);
            if (storeStock == null)
                return false;

            for (OrderItem item : items) {
                int available = storeStock.getOrDefault(item.sku, 0);
                if (available < item.quantity)
                    return false;
            }
            return true;
        }

        @Override
        public String reserveStock(String storeId, List<OrderItem> items) {
            // "Redis Lua Script" Logic simulation - Synchronized for atomicity
            synchronized (this) {
                if (!checkStock(storeId, items)) {
                    throw new RuntimeException("Out of Stock during reservation!");
                }

                // Deduct temporarily
                Map<String, Integer> storeStock = inventoryDb.get(storeId);
                for (OrderItem item : items) {
                    int current = storeStock.get(item.sku);
                    storeStock.put(item.sku, current - item.quantity);
                }

                String resId = UUID.randomUUID().toString();
                reservedStock.put(resId, items);
                System.out.println("[Inventory] Stock reserved. ID: " + resId);
                return resId;
            }
        }

        @Override
        public void commitStock(String storeId, String reservationId) {
            reservedStock.remove(reservationId);
            System.out.println("[Inventory] Stock committed (hard deducted).");
        }

        @Override
        public void releaseStock(String storeId, String reservationId) {
            List<OrderItem> items = reservedStock.remove(reservationId);
            if (items != null) {
                Map<String, Integer> storeStock = inventoryDb.get(storeId);
                for (OrderItem item : items) {
                    storeStock.put(item.sku, storeStock.get(item.sku) + item.quantity);
                }
                System.out.println("[Inventory] Stock rolled back.");
            }
        }
    }

    /**
     * Logistics Logic with Strategy Pattern for Rider Assignment
     */
    static class LogisticsServiceImpl implements LogisticsService {
        List<DarkStore> darkStores = new ArrayList<>();
        List<Rider> allRiders = new ArrayList<>();

        public void addStore(DarkStore store) {
            darkStores.add(store);
        }

        public void addRider(Rider rider) {
            allRiders.add(rider);
        }

        @Override
        public DarkStore findNearestStore(Location userLocation) {
            return darkStores.stream()
                    .filter(store -> store.isServiceable(userLocation))
                    .min(Comparator.comparingDouble(s -> s.location.distanceTo(userLocation)))
                    .orElse(null);
        }

        @Override
        public Rider assignRider(Order order, Location storeLocation) {
            // Strategy: Greedy Proximity (Find closest IDLE rider)
            Rider bestRider = allRiders.stream()
                    .filter(r -> r.status == RiderStatus.IDLE)
                    .min(Comparator.comparingDouble(r -> r.currentLocation.distanceTo(storeLocation)))
                    .orElse(null);

            if (bestRider != null) {
                bestRider.status = RiderStatus.BUSY;
                order.assignedRiderId = bestRider.id;
                System.out.println("[Logistics] Rider assigned: " + bestRider.name + " (Distance: "
                        + String.format("%.2f", bestRider.currentLocation.distanceTo(storeLocation)) + ")");
            } else {
                System.out.println("[Logistics] No riders available! Queuing...");
            }
            return bestRider;
        }
    }

    /**
     * Facade that orchestrates the Order Lifecycle
     */
    static class OrderService {
        private InventoryService inventoryService;
        private LogisticsService logisticsService;
        private PaymentService paymentService;

        public OrderService(InventoryService inv, LogisticsService log, PaymentService pay) {
            this.inventoryService = inv;
            this.logisticsService = log;
            this.paymentService = pay;
        }

        public Order placeOrder(User user, List<OrderItem> items) {
            System.out.println("\n--- Starting Order Placement for " + user.name + " ---");

            // 1. Find Store
            DarkStore store = logisticsService.findNearestStore(user.location);
            if (store == null) {
                System.out.println("Error: No serviceable store found.");
                return null;
            }
            System.out.println("Store identified: " + store.name);

            // 2. Reserve Stock
            String reservationId;
            try {
                reservationId = inventoryService.reserveStock(store.id, items);
            } catch (Exception e) {
                System.out.println("Error: " + e.getMessage());
                return null;
            }

            // 3. Create Order
            Order order = new Order(user.id, store.id, items);
            order.status = OrderStatus.PAYMENT_PENDING;

            // 4. Process Payment
            if (paymentService.processPayment(order)) {
                order.status = OrderStatus.CONFIRMED;
                inventoryService.commitStock(store.id, reservationId);
                System.out.println("Order Confirmed! ID: " + order.orderId);

                // 5. Assign Rider
                logisticsService.assignRider(order, store.location);
                order.status = OrderStatus.DISPATCHED;
            } else {
                order.status = OrderStatus.CANCELLED;
                inventoryService.releaseStock(store.id, reservationId);
                System.out.println("Payment Failed. Order Cancelled.");
            }

            return order;
        }
    }

    // ==========================================
    // 5. MAIN SIMULATION
    // ==========================================
    public static void main(String[] args) {
        // 1. Setup Infrastructure
        InventoryServiceImpl inventory = new InventoryServiceImpl();
        LogisticsServiceImpl logistics = new LogisticsServiceImpl();
        PaymentService payment = (order) -> {
            System.out.println("[Payment] Processing payment...");
            return true; // Mock success
        };

        OrderService orderService = new OrderService(inventory, logistics, payment);

        // 2. Setup Data: Stores
        DarkStore storeA = new DarkStore("S01", "Downtown Store", new Location(0.0, 0.0), 5.0);
        logistics.addStore(storeA);

        // 3. Setup Data: Inventory
        inventory.addStock("S01", "MILK", 10);
        inventory.addStock("S01", "BREAD", 5);

        // 4. Setup Data: Riders
        // Rider 1 is close (0.5 units away), Rider 2 is far (10 units away)
        logistics.addRider(new Rider("R1", "Speedy Gonzalez", new Location(0.1, 0.4)));
        logistics.addRider(new Rider("R2", "Slow Poke", new Location(10.0, 10.0)));

        // 5. Setup Data: User
        User user = new User("U1", "Alice", new Location(1.0, 1.0));

        // 6. Simulation: User Places Order
        List<OrderItem> cart = new ArrayList<>();
        cart.add(new OrderItem("MILK", 2));
        cart.add(new OrderItem("BREAD", 1));

        orderService.placeOrder(user, cart);

        // 7. Simulation: Stockout Scenario
        System.out.println("\n--- Scenario 2: Ordering more than available stock ---");
        List<OrderItem> hugeCart = new ArrayList<>();
        hugeCart.add(new OrderItem("MILK", 100)); // Only 8 left now
        orderService.placeOrder(user, hugeCart);
    }
}
