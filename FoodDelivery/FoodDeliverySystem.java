package FoodDelivery;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * FOOD DELIVERY SYSTEM - LOW LEVEL DESIGN IMPLEMENTATION
 * * This file contains the complete backend structure including:
 * 1. Enums (State Management)
 * 2. Interfaces (Strategy Pattern)
 * 3. Models (Entities)
 * 4. Services (Business Logic)
 */

// ==========================================
// 1. ENUMS & CONSTANTS
// ==========================================

enum OrderStatus {
    CREATED,
    PLACED, // Paid, waiting for restaurant acceptance
    PREPARING, // Accepted by restaurant
    READY_FOR_PICKUP, // Food cooked
    OUT_FOR_DELIVERY, // Driver picked up
    DELIVERED,
    CANCELLED
}

enum PaymentStatus {
    PENDING,
    AUTHORIZED,
    CAPTURED,
    FAILED,
    REFUNDED
}

enum CuisineType {
    ITALIAN, CHINESE, INDIAN, AMERICAN, MEXICAN
}

// ==========================================
// 2. DOMAIN MODELS (ENTITIES)
// ==========================================

class Location {
    double lat;
    double lng;

    public Location(double lat, double lng) {
        this.lat = lat;
        this.lng = lng;
    }

    // Haversine formula for distance in KM
    public double distanceTo(Location other) {
        // Implementation omitted for brevity
        return 0.0;
    }
}

class User {
    String userId;
    String name;
    String email;
    Location currentLocation;

    public User(String userId, String name, Location loc) {
        this.userId = userId;
        this.name = name;
        this.currentLocation = loc;
    }
}

class MenuItem {
    String itemId;
    String name;
    double price;
    boolean isAvailable;
    String category;

    public MenuItem(String id, String name, double price) {
        this.itemId = id;
        this.name = name;
        this.price = price;
        this.isAvailable = true;
    }
}

class Restaurant {
    String restaurantId;
    String name;
    Location location;
    List<MenuItem> menu;
    boolean isActive;
    // Set of active orders currently being prepared
    Set<String> activeOrderIds = new HashSet<>();

    public Restaurant(String id, String name, Location loc) {
        this.restaurantId = id;
        this.name = name;
        this.location = loc;
        this.menu = new ArrayList<>();
        this.isActive = true;
    }

    public void addMenuItem(MenuItem item) {
        this.menu.add(item);
    }
}

class DeliveryPartner {
    String partnerId;
    String name;
    Location currentLocation;
    boolean isOnline;

    // Logic to prevent assigning too many orders
    boolean isAvailable() {
        return isOnline;
    }
}

// Represents an item in the cart or order
class OrderItem {
    String itemId;
    String name; // Snapshot of name at time of order
    double price; // Snapshot of price at time of order
    int quantity;

    public OrderItem(MenuItem item, int qty) {
        this.itemId = item.itemId;
        this.name = item.name;
        this.price = item.price;
        this.quantity = qty;
    }

    public double getTotalPrice() {
        return price * quantity;
    }
}

class Order {
    String orderId;
    String userId;
    String restaurantId;
    String deliveryPartnerId;
    List<OrderItem> items;
    double totalAmount;
    OrderStatus status;
    PaymentStatus paymentStatus;
    LocalDateTime createdAt;

    public Order(String userId, String restaurantId, List<OrderItem> items) {
        this.orderId = UUID.randomUUID().toString();
        this.userId = userId;
        this.restaurantId = restaurantId;
        this.items = items;
        this.status = OrderStatus.CREATED;
        this.paymentStatus = PaymentStatus.PENDING;
        this.createdAt = LocalDateTime.now();
        this.totalAmount = items.stream().mapToDouble(OrderItem::getTotalPrice).sum();
    }
}

class Cart {
    String userId;
    String restaurantId; // User can only order from one restaurant at a time
    List<OrderItem> items = new ArrayList<>();

    public void addItem(MenuItem item, int quantity) {
        // Logic: check if restaurantId matches, if not clear cart or throw error
        items.add(new OrderItem(item, quantity));
    }

    public double calculateTotal() {
        return items.stream().mapToDouble(OrderItem::getTotalPrice).sum();
    }

    public void clear() {
        items.clear();
        restaurantId = null;
    }
}

// ==========================================
// 3. INTERFACES (STRATEGY PATTERN)
// ==========================================

interface IDeliveryAssignmentStrategy {
    Optional<DeliveryPartner> findBestPartner(Order order, List<DeliveryPartner> availablePartners);
}

class NearestDriverStrategy implements IDeliveryAssignmentStrategy {
    @Override
    public Optional<DeliveryPartner> findBestPartner(Order order, List<DeliveryPartner> availablePartners) {
        // Mock logic: return the first partner for now
        // Real logic: Calculate distance between restaurant.location and
        // partner.currentLocation
        return availablePartners.stream().findFirst();
    }
}

// ==========================================
// 4. SERVICE LAYER (BUSINESS LOGIC)
// ==========================================

/**
 * Manages Restaurant Discovery and Menu logic
 */
class RestaurantService {
    private Map<String, Restaurant> restaurantDb = new HashMap<>();

    // Requirement 1: Register and Search
    public List<Restaurant> searchRestaurants(String query, Location userLoc, double radiusKm) {
        return restaurantDb.values().stream()
                .filter(r -> r.isActive && r.name.toLowerCase().contains(query.toLowerCase()))
                .filter(r -> r.location.distanceTo(userLoc) <= radiusKm)
                .collect(Collectors.toList());
    }

    public Restaurant getRestaurant(String id) {
        return restaurantDb.get(id);
    }

    public void registerRestaurant(Restaurant restaurant) {
        restaurantDb.put(restaurant.restaurantId, restaurant);
    }

    // Requirement 2: View Menu (Accessed via getRestaurant(id).menu)
}

/**
 * Manages Cart Operations
 */
class CartService {
    // In-memory cache for carts (e.g., Redis in production)
    private Map<String, Cart> userCarts = new ConcurrentHashMap<>();
    private RestaurantService restaurantService;

    public CartService(RestaurantService restaurantService) {
        this.restaurantService = restaurantService;
    }

    // Requirement 3: Add to Cart
    public void addToCart(User user, String restaurantId, String menuItemId, int quantity) {
        Cart cart = userCarts.computeIfAbsent(user.userId, k -> new Cart());

        // Reset cart if ordering from a different restaurant
        if (cart.restaurantId != null && !cart.restaurantId.equals(restaurantId)) {
            cart.clear();
        }
        cart.restaurantId = restaurantId;

        Restaurant r = restaurantService.getRestaurant(restaurantId);
        MenuItem item = r.menu.stream().filter(m -> m.itemId.equals(menuItemId)).findFirst().orElseThrow();

        cart.addItem(item, quantity);
        System.out.println("Item added to cart for User: " + user.name);
    }

    // Requirement 3: Validate Cart
    public boolean validateCart(Cart cart) {
        Restaurant r = restaurantService.getRestaurant(cart.restaurantId);
        if (!r.isActive)
            return false;

        for (OrderItem orderItem : cart.items) {
            boolean available = r.menu.stream()
                    .anyMatch(m -> m.itemId.equals(orderItem.itemId) && m.isAvailable);
            if (!available)
                return false;
        }
        return true;
    }

    public Cart getUserCart(String userId) {
        return userCarts.get(userId);
    }
}

/**
 * Manages Order Lifecycle and Dispatching
 */
class OrderService {
    private Map<String, Order> orderDb = new ConcurrentHashMap<>();
    private CartService cartService;
    private DeliveryAssignmentService deliveryService;

    public OrderService(CartService cartService, DeliveryAssignmentService deliveryService) {
        this.cartService = cartService;
        this.deliveryService = deliveryService;
    }

    // Requirement 4: Place Order
    public Order placeOrder(User user) {
        Cart cart = cartService.getUserCart(user.userId); // Helper method assumed

        if (!cartService.validateCart(cart)) {
            throw new RuntimeException("Cart contains unavailable items");
        }

        // 1. Create Order
        Order order = new Order(user.userId, cart.restaurantId, new ArrayList<>(cart.items));
        orderDb.put(order.orderId, order);

        // 2. Process Payment (Mock)
        boolean paymentSuccess = processPayment(order);
        if (paymentSuccess) {
            order.status = OrderStatus.PLACED;
            order.paymentStatus = PaymentStatus.CAPTURED;
            cart.clear(); // Clear cart after success

            // 3. Notify Restaurant (Observer pattern usually, direct call here)
            notifyRestaurant(order);
        } else {
            order.status = OrderStatus.CANCELLED;
            order.paymentStatus = PaymentStatus.FAILED;
        }

        return order;
    }

    // Requirement 4: State Lifecycle Management
    public void updateOrderStatus(String orderId, OrderStatus newStatus) {
        Order order = orderDb.get(orderId);
        if (order == null)
            return;

        // Validating state transitions
        if (isValidTransition(order.status, newStatus)) {
            order.status = newStatus;
            System.out.println("Order " + orderId + " moved to " + newStatus);

            // Trigger side effects
            if (newStatus == OrderStatus.PLACED) {
                // Requirement 5: Assign Delivery Partner
                deliveryService.assignDriver(order);
            }
        } else {
            throw new IllegalStateException("Invalid state transition");
        }
    }

    private boolean isValidTransition(OrderStatus current, OrderStatus next) {
        // Simple state machine logic
        // CREATED -> PLACED -> PREPARING -> READY -> OUT -> DELIVERED
        return true; // Simplified for this example
    }

    private boolean processPayment(Order order) {
        System.out.println("Processing payment for amount: " + order.totalAmount);
        return true;
    }

    private void notifyRestaurant(Order order) {
        System.out.println("Notification sent to Restaurant ID: " + order.restaurantId);
    }
}

/**
 * Manages Delivery Partner Assignment
 */
class DeliveryAssignmentService {
    private IDeliveryAssignmentStrategy strategy;
    private List<DeliveryPartner> driversPool = new ArrayList<>();

    public DeliveryAssignmentService(IDeliveryAssignmentStrategy strategy) {
        this.strategy = strategy;
    }

    // Requirement 5: Assign Delivery Partner
    public void assignDriver(Order order) {
        // 1. Find active drivers nearby
        List<DeliveryPartner> available = driversPool.stream()
                .filter(d -> d.isAvailable())
                .collect(Collectors.toList());

        // 2. Use Strategy to pick best driver
        Optional<DeliveryPartner> bestDriver = strategy.findBestPartner(order, available);

        if (bestDriver.isPresent()) {
            DeliveryPartner driver = bestDriver.get();
            order.deliveryPartnerId = driver.partnerId;
            System.out.println("Driver " + driver.name + " assigned to Order " + order.orderId);

            // Notify Driver
            notifyDriver(driver, order);
        } else {
            System.out.println("No drivers available. Retrying...");
            // Logic to retry or expand search radius
        }
    }

    // Requirement 5: Real-time tracking update
    public void updateDriverLocation(String driverId, double lat, double lng) {
        driversPool.stream()
                .filter(d -> d.partnerId.equals(driverId))
                .findFirst()
                .ifPresent(d -> d.currentLocation = new Location(lat, lng));

        // Publish event to WebSocket for user tracking
    }

    private void notifyDriver(DeliveryPartner driver, Order order) {
        System.out.println("Notification sent to Driver: " + driver.name);
    }
}

// ==========================================
// 5. RATING SYSTEM
// ==========================================

class RatingService {
    // Requirement 6: Rate Restaurants and Delivery Partners
    public void submitRating(String orderId, int restaurantStars, int driverStars, String comments) {
        // Validate order is DELIVERED
        // Save ratings to DB
        System.out.println("Rating saved for Order " + orderId);
    }
}

// ==========================================
// MAIN CLASS (Simulation)
// ==========================================
public class FoodDeliverySystem {
    public static void main(String[] args) {
        // 1. Setup Services
        RestaurantService restService = new RestaurantService();
        CartService cartService = new CartService(restService);
        DeliveryAssignmentService deliveryService = new DeliveryAssignmentService(new NearestDriverStrategy());
        OrderService orderService = new OrderService(cartService, deliveryService);

        // 2. Create Actors
        User alice = new User("u1", "Alice", new Location(10.0, 10.0));
        Restaurant pizzaPlace = new Restaurant("r1", "Pizza Palace", new Location(10.1, 10.1));
        MenuItem margherita = new MenuItem("m1", "Margherita", 12.99);

        restService.registerRestaurant(pizzaPlace);
        pizzaPlace.addMenuItem(margherita);

        // 3. User Flow
        System.out.println("--- Starting Simulation ---");

        // Search
        restService.searchRestaurants("Pizza", alice.currentLocation, 5.0);

        // Add to Cart
        cartService.addToCart(alice, "r1", "m1", 2);

        // Place Order
        Order order = orderService.placeOrder(alice);

        // Simulate Lifecycle
        orderService.updateOrderStatus(order.orderId, OrderStatus.PREPARING);
        orderService.updateOrderStatus(order.orderId, OrderStatus.READY_FOR_PICKUP);
        orderService.updateOrderStatus(order.orderId, OrderStatus.OUT_FOR_DELIVERY);
        orderService.updateOrderStatus(order.orderId, OrderStatus.DELIVERED);

        System.out.println("--- Simulation Complete ---");
    }
}