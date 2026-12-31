package com.codewalnut.catalog.controller;

import com.codewalnut.catalog.dto.SearchResponse;
import com.codewalnut.catalog.dto.VisibilityRequest;
import com.codewalnut.catalog.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('VIEWER','ADMIN')")
    public ResponseEntity<?> search(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "") String category,
            @RequestParam(defaultValue = "0")  String page,
            @RequestParam(defaultValue = "20") String size) {

        // Validate page — must be an integer 0–1000
        int pageInt;
        try {
            pageInt = Integer.parseInt(page);
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid page parameter"));
        }
        if (pageInt < 0 || pageInt > 1000) {
            return ResponseEntity.badRequest().body(Map.of("error", "page must be between 0 and 1000"));
        }

        // Validate size — must be an integer 1–100
        int sizeInt;
        try {
            sizeInt = Integer.parseInt(size);
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid size parameter"));
        }
        if (sizeInt < 1 || sizeInt > 100) {
            return ResponseEntity.badRequest().body(Map.of("error", "size must be between 1 and 100"));
        }

        // Validate q length — trim first, then check 80-char limit
        String trimmedQ = (q == null ? "" : q.trim());
        if (trimmedQ.length() > 80) {
            return ResponseEntity.badRequest().body(Map.of("error", "q must not exceed 80 characters after trimming"));
        }

        try {
            SearchResponse response = productService.search(q, category, pageInt, sizeInt);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{id}/visibility")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateVisibility(
            @PathVariable String id,
            @Valid @RequestBody VisibilityRequest request) {
        try {
            productService.setVisibility(id, request.getActive());
            return ResponseEntity.noContent().build();
        } catch (ProductService.ProductNotFoundException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("Validation failed");
        return ResponseEntity.badRequest().body(Map.of("error", msg));
    }
}
