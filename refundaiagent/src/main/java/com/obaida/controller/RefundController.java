package com.obaida.controller;

import com.obaida.service.RefundAgentService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/support")
public class RefundController {

    private final RefundAgentService agentService;

    public RefundController(RefundAgentService agentService) {
        this.agentService = agentService;
    }

    public record ChatRequest(String sessionId, String message) {}
    public record ChatResponse(String reply) {}

    @PostMapping("/chat")
    public ChatResponse handleChat(@RequestBody ChatRequest request) {
        String reply = agentService.chat(request.sessionId(), request.message());
        return new ChatResponse(reply);
    }
}
