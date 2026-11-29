package com.obaida.tools;

import com.obaida.store.RefundApprovalStore;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Component
public class RefundTools {

    private static final double AUTO_APPROVAL_LIMIT = 10_000.00;

    private final StringRedisTemplate redisTemplate;
    private final RefundApprovalStore approvalStore;

    public RefundTools(StringRedisTemplate redisTemplate, RefundApprovalStore approvalStore) {
        this.redisTemplate = redisTemplate;
        this.approvalStore = approvalStore;
    }

    public record FoodOrder(
            String orderId,
            String serviceType,
            String itemSummary,
            double orderAmount,
            double platformFee,
            boolean isDeletedFromHistory,
            boolean restaurantApproved,
            boolean proofSubmitted,
            boolean faultAttributableToPlatformOrRestaurant
    ) {}

    @Tool(description = "Check eligibility of an order, table booking, or membership against refund rules.")
    public String checkOrderEligibility(
            @ToolParam(description = "Order or Booking ID, e.g., ZMT-101") String orderId) {

        FoodOrder order = mockFetchOrder(orderId);
        if (order == null) {
            return "NOT_FOUND: Order " + orderId + " does not exist.";
        }
        if (order.isDeletedFromHistory()) {
            return "INELIGIBLE: Customer deleted Order " + orderId + " from order history. No support or refund is offered on deleted orders.";
        }

        return switch (order.serviceType()) {
            case "ZOMATO_GOLD" ->
                    "INELIGIBLE: Zomato Gold memberships are strictly non-transferable and non-refundable once purchased.";
            case "CATERING" ->
                    "INELIGIBLE_ON_PLATFORM: Zomato acts only as a discovery facilitator for Catering Services. Refunds must be requested directly from the Catering Merchant.";
            case "FOOD_DELIVERY" -> {
                if (!order.faultAttributableToPlatformOrRestaurant() && !order.restaurantApproved()) {
                    yield "INELIGIBLE: Customer-initiated cancellation or unfulfilled cooking instructions without Restaurant Partner permission. Liquidated damages may apply and Platform Charges (₹" + order.platformFee() + ") are non-refundable.";
                }
                if (!order.proofSubmitted() && !order.faultAttributableToPlatformOrRestaurant()) {
                    yield "PROOF_REQUIRED: Order " + orderId + " requires photo/video proof (spillage, wrong item, or quality issue) and Restaurant Partner approval before initiating a refund.";
                }
                double refundableAmount = order.faultAttributableToPlatformOrRestaurant()
                        ? (order.orderAmount() + order.platformFee())
                        : order.orderAmount();

                yield String.format(
                        "ELIGIBLE: Order %s (%s) | Refundable Amount: ₹%.2f (Platform Fee included: %s).%s",
                        order.orderId(), order.itemSummary(), refundableAmount,
                        order.faultAttributableToPlatformOrRestaurant(),
                        refundableAmount > AUTO_APPROVAL_LIMIT ? " [Requires Supervisor Approval > ₹10,000]" : ""
                );
            }
            default -> "ELIGIBLE: Order " + orderId + " verified for ₹" + order.orderAmount();
        };
    }

    @Tool(description = "Process an eligible refund or queue it for supervisor approval if above ₹10,000.")
    public String processRefund(
            @ToolParam(description = "Verified Order ID") String orderId,
            @ToolParam(description = "Verified refund amount in INR") double refundAmount,
            @ToolParam(description = "Customer complaint or cancellation reason") String reason) {

        String lockKey = "refund:lock:" + orderId;
        if (Boolean.FALSE.equals(redisTemplate.opsForValue().setIfAbsent(lockKey, "LOCKED", Duration.ofHours(24)))) {
            return "DUPLICATE: A refund or approval ticket is already active for Order " + orderId + ".";
        }

        if (refundAmount > AUTO_APPROVAL_LIMIT) {
            String ticketId = "APR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            approvalStore.savePending(new RefundApprovalStore.ApprovalTicket(
                    ticketId, orderId, "Zomato Order", refundAmount, reason, "PENDING", null, Instant.now()
            ));
            return "PENDING_APPROVAL: Refund of ₹" + refundAmount + " for " + orderId +
                    " exceeds ₹10,000 and has been queued under Ticket " + ticketId + ".";
        }

        return executeGatewayPayout(orderId, refundAmount, reason);
    }

    @Tool(description = "Check the live approval status of a high-value refund ticket (APR-...).")
    public String checkApprovalTicketStatus(
            @ToolParam(description = "The approval ticket ID starting with APR-") String ticketId) {
        RefundApprovalStore.ApprovalTicket ticket = approvalStore.getTicket(ticketId.toUpperCase());
        if (ticket == null) {
            return "TICKET_NOT_FOUND: No approval ticket found with ID " + ticketId;
        }
        return String.format("Ticket %s | Order: %s | Amount: ₹%.2f | Status: %s | Reviewed By: %s",
                ticket.ticketId(), ticket.orderId(), ticket.amount(), ticket.status(),
                ticket.reviewedBy() != null ? ticket.reviewedBy() : "Awaiting Supervisor");
    }

    public String executeGatewayPayout(String orderId, double amount, String reason) {
        String txnId = "ZMT-RFND-" + System.currentTimeMillis();
        return String.format(
                "SUCCESS: Refund of ₹%.2f initiated to original payment source for Order %s. Transaction ID: %s. Reason: %s",
                amount, orderId, txnId, reason
        );
    }

    private FoodOrder mockFetchOrder(String orderId) {
        return switch (orderId.toUpperCase()) {
            case "ZMT-101" -> new FoodOrder("ZMT-101", "FOOD_DELIVERY", "Paneer Tikka & Garlic Naan", 640.00, 35.00, false, true, true, false);
            case "ZMT-102" -> new FoodOrder("ZMT-102", "FOOD_DELIVERY", "Biryani Combo", 480.00, 30.00, false, false, false, false);
            case "ZMT-103" -> new FoodOrder("ZMT-103", "ZOMATO_GOLD", "Zomato Gold 3-Month Plan", 99.00, 0.00, false, false, false, false);
            case "ZMT-104" -> new FoodOrder("ZMT-104", "FOOD_DELIVERY", "Corporate Party Order", 14500.00, 150.00, false, true, true, true);
            default -> null;
        };
    }
}
