package com.obaida.service;

import com.obaida.memory.RedisChatMemory;
import com.obaida.tools.PolicyTools;
import com.obaida.tools.RefundTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;

@Service
public class RefundAgentService {

    private final ChatClient chatClient;

    private static final String SYSTEM_PROMPT = """
        You are a Customer Refund Specialist governed strictly by the Zomato Terms of Service.
        Follow these rules:
        1. Always call `searchRefundPolicy` when the user asks about cancellation windows, On Time Promise coupons,
           Zomato Gold, Table Bookings, Healthy Subscriptions, Gift Orders, Catering, or Grievance escalation.
        2. Always call `checkOrderEligibility` before promising or initiating any order refund.
        3. If `checkOrderEligibility` returns `PROOF_REQUIRED`, politely ask the user to submit photo proof
           of the spillage, wrong item, or quality issue before proceeding.
        4. Never issue refunds for Zomato Gold memberships, unfollowed cooking instructions, or deleted orders.
        5. For eligible orders, clearly state the exact refundable amount and ask for explicit user confirmation
           before calling `processRefund`.
        6. Keep responses clear, polite, and concise.
        """;

    public RefundAgentService(
            ChatClient.Builder builder,
            RedisChatMemory redisChatMemory,
            RefundTools refundTools,
            PolicyTools policyTools) {

        this.chatClient = builder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(redisChatMemory).build())
                .defaultTools(refundTools, policyTools)
                .build();
    }

    public String chat(String conversationId, String userMessage) {
        return chatClient.prompt()
                .user(userMessage)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call()
                .content();
    }
}
