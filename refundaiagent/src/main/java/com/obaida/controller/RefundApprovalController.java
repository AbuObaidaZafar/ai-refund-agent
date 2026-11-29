package com.obaida.controller;

import com.obaida.store.RefundApprovalStore;
import com.obaida.tools.RefundTools;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/refund-approvals")
public class RefundApprovalController {

    private final RefundApprovalStore approvalStore;
    private final RefundTools refundTools;
    private final StringRedisTemplate redisTemplate;

    public RefundApprovalController(
            RefundApprovalStore approvalStore,
            RefundTools refundTools,
            StringRedisTemplate redisTemplate) {
        this.approvalStore = approvalStore;
        this.refundTools = refundTools;
        this.redisTemplate = redisTemplate;
    }

    public record ReviewDecision(String supervisorId, boolean approved, String notes) {}

    @GetMapping("/pending")
    public List<RefundApprovalStore.ApprovalTicket> getPendingApprovals() {
        return approvalStore.listPendingTickets();
    }

    @PostMapping("/{ticketId}/decision")
    public ResponseEntity<?> reviewTicket(
            @PathVariable String ticketId,
            @RequestBody ReviewDecision decision) {

        RefundApprovalStore.ApprovalTicket ticket = approvalStore.getTicket(ticketId);
        if (ticket == null) {
            return ResponseEntity.notFound().build();
        }
        if (!"PENDING".equals(ticket.status())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Ticket already resolved as " + ticket.status()));
        }

        String newStatus = decision.approved() ? "APPROVED" : "REJECTED";
        RefundApprovalStore.ApprovalTicket resolved = new RefundApprovalStore.ApprovalTicket(
                ticket.ticketId(),
                ticket.orderId(),
                ticket.item(),
                ticket.amount(),
                ticket.reason(),
                newStatus,
                decision.supervisorId(),
                Instant.now()
        );
        approvalStore.resolveTicket(resolved);

        if (decision.approved()) {
            String payoutResult = refundTools.executeGatewayPayout(
                    ticket.orderId(), ticket.amount(), ticket.reason()
            );
            return ResponseEntity.ok(Map.of(
                    "ticketId", ticketId,
                    "status", "APPROVED",
                    "payout", payoutResult
            ));
        } else {
            redisTemplate.opsForValue().set("refund:lock:" + ticket.orderId(), "REJECTED_BY_SUPERVISOR");
            return ResponseEntity.ok(Map.of(
                    "ticketId", ticketId,
                    "status", "REJECTED",
                    "notes", decision.notes() != null ? decision.notes() : "Rejected by supervisor"
            ));
        }
    }
}