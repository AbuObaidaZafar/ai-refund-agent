package com.obaida.controller;

import com.obaida.model.PolicyCountry;
import com.obaida.model.ProductCategory;
import com.obaida.rag.PolicyIngestionService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/policies")
public class PolicyAdminController {

    private final PolicyIngestionService ingestionService;

    public PolicyAdminController(PolicyIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadOrReplacePolicy(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "IN") PolicyCountry country,
            @RequestParam(defaultValue = "GENERAL") ProductCategory category) {

        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Uploaded file is empty"));
        }

        int chunksStored = ingestionService.replacePolicyDocument(
                file.getResource(),
                file.getOriginalFilename(),
                country,
                category
        );

        return ResponseEntity.ok(Map.of(
                "status", "REPLACED_AND_INGESTED",
                "fileName", file.getOriginalFilename(),
                "country", country,
                "category", category,
                "chunksStored", chunksStored
        ));
    }

    @DeleteMapping
    public ResponseEntity<?> deletePolicy(@RequestParam("fileName") String fileName) {
        ingestionService.deleteBySourceFile(fileName);
        return ResponseEntity.ok(Map.of(
                "status", "DELETED",
                "fileName", fileName
        ));
    }
}
