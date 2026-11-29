package com.obaida.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
public class RedisChatMemory implements ChatMemory {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final String PREFIX = "refund:chat:";
    private static final Duration TTL = Duration.ofHours(2);

    public RedisChatMemory(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        String key = PREFIX + conversationId;
        for (Message msg : messages) {
            try {
                String json = objectMapper.writeValueAsString(
                        new StoredMessage(msg.getMessageType().name(), msg.getText())
                );
                redisTemplate.opsForList().rightPush(key, json);
            } catch (JsonProcessingException e) {
                throw new RuntimeException("Failed to serialize chat message", e);
            }
        }
        redisTemplate.expire(key, TTL);
    }

    @Override
    public List<Message> get(String conversationId) {
        String key = PREFIX + conversationId;
        List<String> raw = redisTemplate.opsForList().range(key, 0, -1);
        if (raw == null) return List.of();

        return raw.stream().map(json -> {
            try {
                StoredMessage sm = objectMapper.readValue(json, StoredMessage.class);
                return switch (MessageType.valueOf(sm.role())) {
                    case USER -> (Message) new UserMessage(sm.content());
                    case ASSISTANT -> new AssistantMessage(sm.content());
                    case SYSTEM -> new SystemMessage(sm.content());
                    default -> new UserMessage(sm.content());
                };
            } catch (Exception e) {
                throw new RuntimeException("Failed to deserialize chat message", e);
            }
        }).toList();
    }

    @Override
    public void clear(String conversationId) {
        redisTemplate.delete(PREFIX + conversationId);
    }

    private record StoredMessage(String role, String content) {}
}
