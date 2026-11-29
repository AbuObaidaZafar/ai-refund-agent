package com.obaida.rag;

import com.obaida.model.PolicyCountry;
import com.obaida.model.ProductCategory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class ZomatoPolicyBootstrap implements CommandLineRunner {

    private final PolicyIngestionService ingestionService;
    private final StringRedisTemplate redisTemplate;

    @Value("classpath:docs/Refund Policy.pdf")
    private Resource zomatoPolicyPdf;

    public ZomatoPolicyBootstrap(PolicyIngestionService ingestionService, StringRedisTemplate redisTemplate) {
        this.ingestionService = ingestionService;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void run(String... args) {
        String ingestionFlag = "policy:ingested:zomato:v1";
        if (Boolean.TRUE.equals(redisTemplate.hasKey(ingestionFlag)) || !zomatoPolicyPdf.exists()) {
            return;
        }

        ingestionService.replacePolicyDocument(
                zomatoPolicyPdf,
                "Refund Policy.pdf",
                PolicyCountry.IN,
                ProductCategory.GENERAL
        );
        redisTemplate.opsForValue().set(ingestionFlag, "true");
    }
}
