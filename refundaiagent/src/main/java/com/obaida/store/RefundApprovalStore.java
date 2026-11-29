package com.obaida.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Component
public class RefundApprovalStore {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String TICKET_PREFIX = "refund:approval:ticket:";
    private static final String PENDING_SET = "refund:approvals:pending";
    private static final Duration TICKET_TTL = Duration.ofHours(24);

    public RefundApprovalStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    public record ApprovalTicket(
            String ticketId,
            String orderId,
            String item,
            double amount,
            String reason,
            String status,       // PENDING, APPROVED, REJECTED
            String reviewedBy,
            Instant createdAt
    ) {}

    public void savePending(ApprovalTicket ticket) {
        try {
            String key = TICKET_PREFIX + ticket.ticketId();
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(ticket), TICKET_TTL);
            redisTemplate.opsForSet().add(PENDING_SET, ticket.ticketId());
        } catch (Exception e) {
            throw new RuntimeException("Failed to save approval ticket in Redis", e);
        }
    }

    public ApprovalTicket getTicket(String ticketId) {
        String json = redisTemplate.opsForValue().get(TICKET_PREFIX + ticketId);
        if (json == null) return null;
        try {
            return objectMapper.readValue(json, ApprovalTicket.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to read approval ticket from Redis", e);
        }
    }

    public List<ApprovalTicket> listPendingTickets() {
        Set<String> ids = redisTemplate.opsForSet().members(PENDING_SET);
        if (ids == null || ids.isEmpty()) return List.of();
        return ids.stream()
                .map(this::getTicket)
                .filter(Objects::nonNull)
                .toList();
    }

    public void resolveTicket(ApprovalTicket updatedTicket) {
        try {
            String key = TICKET_PREFIX + updatedTicket.ticketId();
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(updatedTicket), TICKET_TTL);
            redisTemplate.opsForSet().remove(PENDING_SET, updatedTicket.ticketId());
        } catch (Exception e) {
            throw new RuntimeException("Failed to resolve approval ticket in Redis", e);
        }
    }
}
