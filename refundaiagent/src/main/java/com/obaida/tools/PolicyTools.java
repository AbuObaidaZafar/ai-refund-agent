package com.obaida.tools;

import com.obaida.model.PolicyCountry;
import com.obaida.model.ProductCategory;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class PolicyTools {

    private final VectorStore vectorStore;

    public PolicyTools(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Tool(description = """
        Search the official Zomato Terms of Service and Refund Policy knowledge base for rules,
        cancellation terms, On Time Promise coupons, Zomato Gold, Table Bookings, Healthy Subscriptions,
        Gift Orders, Catering, or Grievance contacts.
        """)
    public String searchRefundPolicy(
            @ToolParam(description = "Semantic search query describing the policy clause to look up")
            String policyQuery,

            @ToolParam(description = "Country inferred from user context (IN, UAE, LEBANON, US, GLOBAL). Default GLOBAL.")
            PolicyCountry country,

            @ToolParam(description = "Service category inferred from the user query. Default GENERAL.")
            ProductCategory category) {

        PolicyCountry targetCountry = (country != null) ? country : PolicyCountry.GLOBAL;
        ProductCategory targetCategory = (category != null) ? category : ProductCategory.GENERAL;

        FilterExpressionBuilder b = new FilterExpressionBuilder();
        var filterExpression = b.and(
                b.in("country", targetCountry.name(), PolicyCountry.GLOBAL.name(), PolicyCountry.IN.name()),
                b.in("category", targetCategory.name(), ProductCategory.GENERAL.name())
        ).build();

        List<Document> matches = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(policyQuery)
                        .topK(4)
                        .similarityThreshold(0.65)
                        .filterExpression(filterExpression)
                        .build()
        );

        if (matches.isEmpty()) {
            return "NO_POLICY_FOUND: No matching policy clauses found.";
        }

        return matches.stream()
                .map(doc -> String.format("[Source: %s | Country: %s | Category: %s]\n%s",
                        doc.getMetadata().getOrDefault("sourceFile", "Policy"),
                        doc.getMetadata().getOrDefault("country", "IN"),
                        doc.getMetadata().getOrDefault("category", "GENERAL"),
                        doc.getText()))
                .collect(Collectors.joining("\n---\n"));
    }
}
