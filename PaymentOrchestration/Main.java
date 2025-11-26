package PaymentOrchestration;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ==========================================
 * PART 1: ENUMS & CONSTANTS
 * ==========================================
 */

enum PaymentStatus {
    CREATED, // Order created in system
    ROUTED, // Provider selected
    INITIATED, // Sent to Provider
    PENDING_USER_ACTION, // Waiting for OTP/3DS
    AUTHORIZED, // Money blocked
    CAPTURED, // Money in account
    FAILED, // Error
    REFUNDED // Money returned
}

enum ProviderType {
    RAZORPAY,
    CASHFREE,
    STRIPE,
    JUSPAY
}

enum Currency {
    USD, INR, EUR
}

/**
 * ==========================================
 * PART 2: DOMAIN MODELS (Database Entities)
 * ==========================================
 */

// Represents the Merchant/Client using our Orchestrator
class Merchant {
    String id;
    String name;
    String webhookUrl;
    Map<ProviderType, String> providerConfig; // Stores API Keys encrypted

    public Merchant(String id, String name) {
        this.id = id;
        this.name = name;
    }
}

// Represents the intent to pay
class Order {
    String id;
    String merchantId;
    BigDecimal amount;
    Currency currency;
    PaymentStatus status;
    String idempotencyKey;
    LocalDateTime createdAt;

    public Order(String merchantId, BigDecimal amount, Currency currency) {
        this.id = UUID.randomUUID().toString();
        this.merchantId = merchantId;
        this.amount = amount;
        this.currency = currency;
        this.status = PaymentStatus.CREATED;
        this.createdAt = LocalDateTime.now();
    }
}

// Represents an actual transaction attempt with a specific provider
class PaymentAttempt {
    String id;
    String orderId;
    ProviderType provider;
    String providerTransactionId; // The ID returned by Razorpay/Stripe
    PaymentStatus status;
    String rawResponse; // For auditing
    LocalDateTime createdAt;

    public PaymentAttempt(String orderId, ProviderType provider) {
        this.id = UUID.randomUUID().toString();
        this.orderId = orderId;
        this.provider = provider;
        this.status = PaymentStatus.INITIATED;
        this.createdAt = LocalDateTime.now();
    }
}

/**
 * ==========================================
 * PART 3: DTOs (Data Transfer Objects)
 * ==========================================
 */

class PaymentRequestDTO {
    public String merchantId;
    public BigDecimal amount;
    public String currency;
    public String customerId;
    public String callbackUrl;
}

class PaymentResponseDTO {
    public String orderId;
    public String status;
    public String redirectUrl; // If UI is hosted by Provider
    public Map<String, String> metaData; // Any tokens needed for frontend SDKs
}

class WebhookPayload {
    public String providerTransactionId;
    public String status; // Provider specific status string
    public String signature;
    public String rawBody;
}

/**
 * ==========================================
 * PART 4: THE STRATEGY PATTERN (Interfaces)
 * ==========================================
 */

// Universal Interface that ALL providers must implement
interface IPaymentGateway {
    // 1. Initiate Payment
    GatewayResponse initiate(Order order, Merchant merchant);

    // 2. Verify/Check Status
    GatewayResponse verify(String providerTransactionId, Merchant merchant);

    // 3. Process Refund
    GatewayResponse refund(String providerTransactionId, BigDecimal amount, Merchant merchant);

    // 4. Validate Webhook Signature
    boolean validateWebhook(WebhookPayload payload, Merchant merchant);

    ProviderType getProviderName();
}

// Standardized response from the specific adapters
class GatewayResponse {
    public boolean isSuccess;
    public String providerId; // The ID from the gateway (e.g., "pay_29383")
    public PaymentStatus mappedStatus;
    public String redirectUrl;
    public String errorMessage;
}

/**
 * ==========================================
 * PART 5: CONCRETE ADAPTERS
 * ==========================================
 */

class RazorpayAdapter implements IPaymentGateway {
    @Override
    public GatewayResponse initiate(Order order, Merchant merchant) {
        // Logic: Construct Razorpay JSON -> HTTP POST -> Parse Response
        System.out.println("Calling Razorpay API for Order: " + order.id);

        GatewayResponse response = new GatewayResponse();
        response.isSuccess = true;
        response.providerId = "rzp_" + UUID.randomUUID().toString().substring(0, 8);
        response.redirectUrl = response.providerId;
        response.mappedStatus = PaymentStatus.PENDING_USER_ACTION;
        return response;
    }

    @Override
    public GatewayResponse verify(String providerTransactionId, Merchant merchant) {
        // Call Razorpay GET /payments/{id}
        return new GatewayResponse();
    }

    @Override
    public GatewayResponse refund(String providerTransactionId, BigDecimal amount, Merchant merchant) {
        // Call Razorpay POST /refunds
        return new GatewayResponse();
    }

    @Override
    public boolean validateWebhook(WebhookPayload payload, Merchant merchant) {
        // HmacSHA256 logic here
        return true;
    }

    @Override
    public ProviderType getProviderName() {
        return ProviderType.RAZORPAY;
    }
}

class CashfreeAdapter implements IPaymentGateway {
    // Implementation for Cashfree...
    @Override
    public GatewayResponse initiate(Order order, Merchant merchant) {
        System.out.println("Calling Cashfree API for Order: " + order.id);
        GatewayResponse response = new GatewayResponse();
        response.isSuccess = true;
        response.providerId = "cf_" + UUID.randomUUID().toString().substring(0, 8);
        response.redirectUrl = response.providerId;
        response.mappedStatus = PaymentStatus.PENDING_USER_ACTION;
        return response;
    }

    @Override
    public GatewayResponse verify(String id, Merchant m) {
        return new GatewayResponse();
    }

    @Override
    public GatewayResponse refund(String id, BigDecimal amt, Merchant m) {
        return new GatewayResponse();
    }

    @Override
    public boolean validateWebhook(WebhookPayload p, Merchant m) {
        return true;
    }

    @Override
    public ProviderType getProviderName() {
        return ProviderType.CASHFREE;
    }
}

/**
 * ==========================================
 * PART 6: FACTORY & ROUTING ENGINE
 * ==========================================
 */

class ProviderFactory {
    private Map<ProviderType, IPaymentGateway> providers = new HashMap<>();

    public ProviderFactory() {
        providers.put(ProviderType.RAZORPAY, new RazorpayAdapter());
        providers.put(ProviderType.CASHFREE, new CashfreeAdapter());
    }

    public IPaymentGateway get(ProviderType type) {
        return providers.get(type);
    }
}

class SmartRouter {
    // In a real system, this would fetch rules from DB or Redis
    public ProviderType route(Order order) {
        // Rule 1: High value transactions go to Razorpay (better success rate presumed)
        if (order.amount.compareTo(new BigDecimal("10000")) > 0) {
            return ProviderType.RAZORPAY;
        }
        // Rule 2: Default to Cashfree (lower MDR cost)
        return ProviderType.CASHFREE;
    }
}

/**
 * ==========================================
 * PART 7: ORCHESTRATOR SERVICE (The Main Logic)
 * ==========================================
 */

class PaymentOrchestratorService {

    // Mock Repositories (In real app, these are Interfaces extending JpaRepository)
    private Map<String, Order> orderRepo = new ConcurrentHashMap<>();
    private Map<String, PaymentAttempt> attemptRepo = new ConcurrentHashMap<>();
    private Map<String, Merchant> merchantRepo = new ConcurrentHashMap<>();

    private ProviderFactory providerFactory = new ProviderFactory();
    private SmartRouter smartRouter = new SmartRouter();

    public PaymentOrchestratorService() {
        // Seed dummy merchant
        merchantRepo.put("mer_123", new Merchant("mer_123", "Acme Corp"));
    }

    /**
     * CORE FUNCTION 1: Initiate Payment
     * Handles order creation, routing, and provider interaction.
     */
    public PaymentResponseDTO createPayment(PaymentRequestDTO request) throws Exception {

        // 1. Validate Merchant
        Merchant merchant = merchantRepo.get(request.merchantId);
        if (merchant == null)
            throw new Exception("Invalid Merchant");

        // 2. Create Order (State: CREATED)
        Order order = new Order(
                request.merchantId,
                request.amount,
                Currency.valueOf(request.currency));
        orderRepo.put(order.id, order);

        // 3. Dynamic Routing
        ProviderType selectedProvider = smartRouter.route(order);
        order.status = PaymentStatus.ROUTED;

        // 4. Create Attempt Record (State: INITIATED)
        PaymentAttempt attempt = new PaymentAttempt(order.id, selectedProvider);
        attemptRepo.put(attempt.id, attempt);

        // 5. Get Strategy and Execute
        IPaymentGateway gateway = providerFactory.get(selectedProvider);
        GatewayResponse gatewayResp = gateway.initiate(order, merchant);

        // 6. Update Attempt based on synchronous response
        if (gatewayResp.isSuccess) {
            attempt.providerTransactionId = gatewayResp.providerId;
            attempt.status = gatewayResp.mappedStatus; // Usually PENDING_USER_ACTION
            order.status = gatewayResp.mappedStatus;
        } else {
            attempt.status = PaymentStatus.FAILED;
            order.status = PaymentStatus.FAILED;
            // logic to retry with different provider could go here
        }

        // 7. Construct Client Response
        PaymentResponseDTO response = new PaymentResponseDTO();
        response.orderId = order.id;
        response.status = order.status.toString();
        response.redirectUrl = gatewayResp.redirectUrl;

        return response;
    }

    /**
     * CORE FUNCTION 2: Webhook Handler
     * Updates state asynchronously. Must be Idempotent.
     */
    public void handleProviderWebhook(String providerName, WebhookPayload payload) {
        try {
            ProviderType type = ProviderType.valueOf(providerName.toUpperCase());
            IPaymentGateway gateway = providerFactory.get(type);

            // 1. Find Attempt by Provider Transaction ID (e.g., "rzp_123")
            PaymentAttempt attempt = findAttemptByProviderId(payload.providerTransactionId);
            if (attempt == null) {
                System.out.println("Ignored: Unknown transaction " + payload.providerTransactionId);
                return;
            }

            Merchant merchant = merchantRepo.get(orderRepo.get(attempt.orderId).merchantId);

            // 2. Security: Verify Signature
            if (!gateway.validateWebhook(payload, merchant)) {
                throw new SecurityException("Invalid Webhook Signature");
            }

            // 3. Idempotency Check: Don't process if already final
            if (attempt.status == PaymentStatus.CAPTURED || attempt.status == PaymentStatus.FAILED) {
                System.out.println("Ignored: Duplicate webhook for " + attempt.id);
                return;
            }

            // 4. Map Status (Provider String -> Internal Enum)
            PaymentStatus newStatus = mapProviderStatus(payload.status);

            // 5. Update State
            attempt.status = newStatus;
            Order order = orderRepo.get(attempt.orderId);
            order.status = newStatus; // Simplify: Order takes status of latest attempt

            System.out.println("Webhook Processed. Order " + order.id + " is now " + newStatus);

            // 6. Notify Merchant (Async)
            notifyMerchantWebhook(merchant.webhookUrl, order);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * CORE FUNCTION 3: Refunds
     */
    public boolean initiateRefund(String orderId, BigDecimal amount) {
        Order order = orderRepo.get(orderId);

        // 1. Validation
        if (order.status != PaymentStatus.CAPTURED)
            return false;

        // 2. Find the successful attempt
        PaymentAttempt successfulAttempt = findSuccessfulAttempt(orderId);
        Merchant merchant = merchantRepo.get(order.merchantId);
        IPaymentGateway gateway = providerFactory.get(successfulAttempt.provider);

        // 3. Call Provider Refund API
        GatewayResponse resp = gateway.refund(successfulAttempt.providerTransactionId, amount, merchant);

        // 4. Update DB
        if (resp.isSuccess) {
            order.status = PaymentStatus.REFUNDED; // In reality, we'd have a separate Refund table
            return true;
        }
        return false;
    }

    // Helper functions
    private PaymentAttempt findAttemptByProviderId(String providerId) {
        if (providerId == null)
            return null;
        return attemptRepo.values().stream()
                .filter(a -> providerId.equals(a.providerTransactionId))
                .findFirst().orElse(null);
    }

    private PaymentAttempt findSuccessfulAttempt(String orderId) {
        return attemptRepo.values().stream()
                .filter(a -> a.orderId.equals(orderId) && a.status == PaymentStatus.CAPTURED)
                .findFirst().orElse(null);
    }

    private PaymentStatus mapProviderStatus(String providerStatus) {
        if ("payment.captured".equalsIgnoreCase(providerStatus) || "SUCCESS".equalsIgnoreCase(providerStatus))
            return PaymentStatus.CAPTURED;
        if ("payment.failed".equalsIgnoreCase(providerStatus) || "FAILED".equalsIgnoreCase(providerStatus))
            return PaymentStatus.FAILED;
        return PaymentStatus.PENDING_USER_ACTION;
    }

    private void notifyMerchantWebhook(String url, Order order) {
        // HTTP POST to Merchant's server
        System.out.println("Notifying Merchant at " + url + " about " + order.id);
    }
}

/**
 * ==========================================
 * PART 8: MAIN EXECUTION (Simulating Client)
 * ==========================================
 */
public class Main {
    public static void main(String[] args) {
        try {
            PaymentOrchestratorService service = new PaymentOrchestratorService();

            // 1. Client initiates checkout
            System.out.println("--- Starting Checkout ---");
            PaymentRequestDTO request = new PaymentRequestDTO();
            request.merchantId = "mer_123";
            request.amount = new BigDecimal("15000"); // High amount -> Should Route to RAZORPAY
            request.currency = "INR";

            PaymentResponseDTO response = service.createPayment(request);
            System.out.println("Order Created: " + response.orderId);
            System.out.println("Redirect User To: " + response.redirectUrl);

            // 2. Simulate Webhook coming from Razorpay later
            System.out.println("\n--- Simulating Webhook ---");
            WebhookPayload payload = new WebhookPayload();
            payload.providerTransactionId = response.redirectUrl; // Using dummy ID from mock
            payload.status = "payment.captured";
            payload.signature = "valid_signature";

            // In a real app, looking up which attempt maps to which provider is done via DB
            // Here we assume it's a Razorpay webhook
            service.handleProviderWebhook("RAZORPAY", payload);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}