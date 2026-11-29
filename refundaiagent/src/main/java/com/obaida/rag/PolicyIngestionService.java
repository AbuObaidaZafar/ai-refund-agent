package com.obaida.rag;

import com.obaida.model.PolicyCountry;
import com.obaida.model.ProductCategory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class PolicyIngestionService {

    private final VectorStore vectorStore;

    public PolicyIngestionService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    public void deleteBySourceFile(String filename) {
        Filter.Expression filter = new FilterExpressionBuilder()
                .eq("sourceFile", filename)
                .build();
        vectorStore.delete(filter);
    }

    public int replacePolicyDocument(
            Resource fileResource,
            String filename,
            PolicyCountry country,
            ProductCategory category) {

        String safeFilename = (filename != null && !filename.isBlank())
                ? filename
                : "uploaded-policy.pdf";


        deleteBySourceFile(safeFilename);


        TikaDocumentReader reader = new TikaDocumentReader(fileResource);
        TokenTextSplitter splitter = new TokenTextSplitter(800, 200, 10, 10000, true);
        List<Document> chunks = splitter.apply(reader.get());


        chunks.forEach(doc -> doc.getMetadata().putAll(Map.of(
                "country", country.name(),
                "category", category.name(),
                "sourceFile", safeFilename
        )));


        vectorStore.add(chunks);
        return chunks.size();
    }
}
