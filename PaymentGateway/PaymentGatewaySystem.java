package PaymentGateway;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SINGLE FILE PAYMENT GATEWAY IMPLEMENTATION
 * * Contains:
 * 1. Domain Models (Order, Payment, Merchant)
 * 2. Enums (Status, Currency)
 * 3. Strategy/Adapter Pattern for Banks (HDFC, Stripe)
 * 4. Core Service Logic (Idempotency, Routing, State Management)
 */
public class PaymentGatewaySystem {

    public static void main(String[] args) {
        System.out.println("=== Starting Payment Gateway Service ===");
        PaymentService service = new PaymentService();

        // 1. Merchant Onboarding (Mock)
        Merchant merchant = new Merchant("Amazon_India");
        System.out.println("Merchant Created: " + merchant.getName());

        // 2. Create Order
        System.out.println("\n[Step 1] Merchant creates an Order");
        Order order = service.createOrder(merchant.getId(), new BigDecimal("1500.00"), Currency.INR);

        // 3. User Initiates Payment (First Attempt - Idempotency Key A)
        System.out.println("\n[Step 2] User initiates Payment (Credit Card)");
        PaymentRequest req = new PaymentRequest();
        req.orderId = order.getId();
        req.amount = order.getAmount();
        req.currency = "INR";
        req.method = PaymentMethod.CREDIT_CARD;
        req.cardNumber = "4111-1111-1111-1111"; // Mock data

        String idempotencyKey = "key_unique_user_request_001";
        PaymentResponse response = service.initiatePayment(req, idempotencyKey);

        System.out.println("--> Gateway Response: " + response.status);
        System.out.println("--> Redirect URL: " + response.redirectUrl);

        // 4. Simulate Network Retry (Idempotency Check)
        System.out.println("\n[Step 3] Network Retry with same Idempotency Key");
        PaymentResponse retryResponse = service.initiatePayment(req, idempotencyKey);
        System.out.println("--> Retry Response (Should match original): " + retryResponse.paymentId);

        // 5. Simulate Bank Webhook (Asynchronous Callback)
        System.out.println("\n[Step 4] Simulating Bank Webhook (Success)");
        service.handleAcquirerWebhook(response.paymentId, "SUCCESS", "valid_signature_hash");

        // 6. Check Final Order Status
        Order finalOrder = service.getOrder(order.getId());
        System.out.println("\n[Step 5] Final Order Status: " + finalOrder.getStatus());
    }
}

// ==========================================
// DOMAIN LAYER
// ==========================================

enum PaymentStatus {
    CREATED, PENDING, AUTHORIZED, CAPTURED, PAID, FAILED, REFUNDED
}

enum PaymentMethod {
    UPI, CREDIT_CARD, NETBANKING
}

enum Currency {
    INR, USD, EUR
}

class Merchant {
    private String id;
    private String name;

    public Merchant(String name) {
        this.id = "merch_" + UUID.randomUUID().toString().substring(0, 8);
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}

class Order {
    private String id;
    private String merchantId;
    private BigDecimal amount;
    private Currency currency;
    private PaymentStatus status;

    public Order(String merchantId, BigDecimal amount, Currency currency) {
        this.id = "ord_" + UUID.randomUUID().toString().substring(0, 8);
        this.merchantId = merchantId;
        this.amount = amount;
        this.currency = currency;
        this.status = PaymentStatus.CREATED;
    }

    public String getId() {
        return id;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Currency getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
    }
}

class Payment {
    private String id;
    private String orderId;
    private BigDecimal amount;
    private Currency currency;
    private PaymentStatus status;
    private String gatewayReferenceId;
    private String acquirerName;

    public Payment(String orderId, BigDecimal amount, Currency currency) {
        this.id = "pay_" + UUID.randomUUID().toString().substring(0, 8);
        this.orderId = orderId;
        this.amount = amount;
        this.currency = currency;
        this.status = PaymentStatus.PENDING;
    }

    public String getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public Currency getCurrency() {
        return currency;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
    }

    public void setGatewayReferenceId(String ref) {
        this.gatewayReferenceId = ref;
    }

    public void setAcquirerName(String name) {
        this.acquirerName = name;
    }
}

class PaymentRequest {
    public String orderId;
    public PaymentMethod method;
    public BigDecimal amount;
    public String currency;
    public String cardNumber;
}

class PaymentResponse {
    public String paymentId;
    public String status;
    public String redirectUrl;

    public PaymentResponse(String paymentId, String status, String redirectUrl) {
        this.paymentId = paymentId;
        this.status = status;
        this.redirectUrl = redirectUrl;
    }
}

// ==========================================
// INTEGRATION LAYER (ADAPTERS)
// ==========================================

class GatewayResult {
    private boolean success;
    private String gatewayTransactionId;
    private String redirectUrl;

    public GatewayResult(boolean success, String txId, String url) {
        this.success = success;
        this.gatewayTransactionId = txId;
        this.redirectUrl = url;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getGatewayTransactionId() {
        return gatewayTransactionId;
    }

    public String getRedirectUrl() {
        return redirectUrl;
    }
}

interface AcquirerGateway {
    String getIdentifier();

    GatewayResult authorize(Payment payment, PaymentRequest details);
}

// Adapter for HDFC Bank
class HDFCGatewayAdapter implements AcquirerGateway {
    @Override
    public String getIdentifier() {
        return "HDFC_BANK";
    }

    @Override
    public GatewayResult authorize(Payment payment, PaymentRequest details) {
        System.out.println("   [HDFC Adapter] Connecting to HDFC Core Banking...");
        // Mocking external API call
        return new GatewayResult(true, "hdfc_tx_" + System.currentTimeMillis(), "https://hdfc.com/secure/3ds");
    }
}

// Adapter for Stripe
class StripeGatewayAdapter implements AcquirerGateway {
    @Override
    public String getIdentifier() {
        return "STRIPE_GLOBAL";
    }

    @Override
    public GatewayResult authorize(Payment payment, PaymentRequest details) {
        System.out.println("   [Stripe Adapter] Connecting to Stripe API...");
        return new GatewayResult(true, "ch_stripe_" + System.currentTimeMillis(), "https://stripe.com/checkout");
    }
}

class GatewayRouter {
    private final HDFCGatewayAdapter hdfc = new HDFCGatewayAdapter();
    private final StripeGatewayAdapter stripe = new StripeGatewayAdapter();

    public AcquirerGateway route(Payment payment) {
        // Simple routing logic: INR goes to HDFC, others to Stripe
        if (payment.getCurrency() == Currency.INR) {
            System.out.println("   [Router] Routing to Local Acquirer (HDFC)");
            return hdfc;
        } else {
            System.out.println("   [Router] Routing to Global Acquirer (Stripe)");
            return stripe;
        }
    }
}

// ==========================================
// SERVICE LAYER
// ==========================================

class PaymentService {
    // In-memory databases
    private Map<String, Order> orderRepository = new ConcurrentHashMap<>();
    private Map<String, Payment> paymentRepository = new ConcurrentHashMap<>();
    private Map<String, String> idempotencyStore = new ConcurrentHashMap<>(); // Key -> PaymentID

    private GatewayRouter gatewayRouter = new GatewayRouter();

    public Order getOrder(String id) {
        return orderRepository.get(id);
    }

    public Order createOrder(String merchantId, BigDecimal amount, Currency currency) {
        Order order = new Order(merchantId, amount, currency);
        orderRepository.put(order.getId(), order);
        System.out.println("   [DB] Order stored: " + order.getId() + " | Status: " + order.getStatus());
        return order;
    }

    public PaymentResponse initiatePayment(PaymentRequest request, String idempotencyKey) {
        // 1. Idempotency Check
        if (idempotencyStore.containsKey(idempotencyKey)) {
            System.out.println("   [Idempotency] Duplicate request detected. Returning cached response.");
            String existingPaymentId = idempotencyStore.get(idempotencyKey);
            Payment existing = paymentRepository.get(existingPaymentId);
            return new PaymentResponse(existing.getId(), existing.getStatus().toString(), "https://cached-url.com");
        }

        Order order = orderRepository.get(request.orderId);
        if (order == null)
            throw new RuntimeException("Order not found");

        // 2. Create Payment Record
        Payment payment = new Payment(order.getId(), order.getAmount(), order.getCurrency());
        paymentRepository.put(payment.getId(), payment);

        // Lock key immediately
        idempotencyStore.put(idempotencyKey, payment.getId());

        // 3. Route
        AcquirerGateway gateway = gatewayRouter.route(payment);
        payment.setAcquirerName(gateway.getIdentifier());

        // 4. Authorize via Adapter
        try {
            GatewayResult result = gateway.authorize(payment, request);

            if (result.isSuccess()) {
                payment.setGatewayReferenceId(result.getGatewayTransactionId());
                payment.setStatus(PaymentStatus.AUTHORIZED);
                System.out.println("   [Service] Payment Authorized. Pending User Action.");
                return new PaymentResponse(payment.getId(), "AUTHORIZED", result.getRedirectUrl());
            } else {
                payment.setStatus(PaymentStatus.FAILED);
                return new PaymentResponse(payment.getId(), "FAILED", null);
            }
        } catch (Exception e) {
            payment.setStatus(PaymentStatus.FAILED);
            return new PaymentResponse(payment.getId(), "ERROR", null);
        }
    }

    public void handleAcquirerWebhook(String paymentId, String status, String signature) {
        Payment payment = paymentRepository.get(paymentId);
        if (payment == null)
            return;

        // Simulate locking logic for thread safety
        synchronized (payment) {
            System.out.println("   [Webhook] Processing callback for " + paymentId);

            if ("SUCCESS".equals(status)) {
                // Update Payment
                payment.setStatus(PaymentStatus.CAPTURED);

                // Update Order
                Order order = orderRepository.get(payment.getOrderId());
                order.setStatus(PaymentStatus.PAID);

                System.out.println("   [Webhook] Payment CAPTURED. Order marked PAID.");
                // Trigger merchant notification here...
            } else {
                payment.setStatus(PaymentStatus.FAILED);
                System.out.println("   [Webhook] Payment FAILED.");
            }
        }
    }
}
