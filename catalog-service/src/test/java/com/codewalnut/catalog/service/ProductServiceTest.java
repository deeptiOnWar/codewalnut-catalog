package com.codewalnut.catalog.service;

import com.codewalnut.catalog.dto.SearchResponse;
import com.codewalnut.catalog.model.Product;
import com.codewalnut.catalog.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductServiceTest {

    private MongoTemplate mongoTemplate;
    private ProductRepository productRepository;
    private ProductService productService;

    @BeforeEach
    void setUp() {
        mongoTemplate = mock(MongoTemplate.class);
        productRepository = mock(ProductRepository.class);
        productService = new ProductService(mongoTemplate, productRepository);
    }

    // ---- normalisation & search logic ----

    @Test
    @DisplayName("Blank q matches all active — no nameKey filter, count is called")
    void blankQ_matchesAllActive() {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(3L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());

        SearchResponse resp = productService.search("", "", 0, 20);

        assertThat(resp.getTotal()).isEqualTo(3L);
        verify(mongoTemplate, times(1)).count(any(Query.class), eq(Product.class));
    }

    @Test
    @DisplayName("Whitespace-only q is treated as blank")
    void whitespaceOnlyQ_treatedAsBlank() {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(2L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());

        SearchResponse resp = productService.search("   ", "", 0, 20);

        assertThat(resp.getTotal()).isEqualTo(2L);
    }

    @Test
    @DisplayName("Unknown category throws IllegalArgumentException")
    void invalidCategory_throws() {
        assertThatThrownBy(() -> productService.search("alpha", "TO", 0, 20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid category");
    }

    @Test
    @DisplayName("Valid categories do not throw")
    void validCategories_doNotThrow() {
        for (String cat : List.of("TOOLS", "OFFICE", "ELECTRONICS")) {
            when(mongoTemplate.count(any(), eq(Product.class))).thenReturn(0L);
            when(mongoTemplate.find(any(), eq(Product.class))).thenReturn(List.of());
            assertThatCode(() -> productService.search("", cat, 0, 20)).doesNotThrowAnyException();
        }
    }

    // ---- pagination maths ----

    @Test
    @DisplayName("total=3, size=2 → totalPages=2")
    void pagination_total3_size2_gives2Pages() {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(3L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());

        assertThat(productService.search("", "", 0, 2).getTotalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("total=4, size=2 → totalPages=2 (exact division)")
    void pagination_total4_size2_gives2Pages() {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(4L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());

        assertThat(productService.search("", "", 0, 2).getTotalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("total=0 → totalPages=0 and total=0")
    void pagination_total0_gives0Pages() {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(0L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());

        SearchResponse resp = productService.search("", "", 0, 20);
        assertThat(resp.getTotalPages()).isEqualTo(0);
        assertThat(resp.getTotal()).isEqualTo(0L);
    }

    // ---- visibility ----

    @Test
    @DisplayName("Unknown product id throws ProductNotFoundException")
    void unknownId_throwsNotFound() {
        when(productRepository.existsById("UNKNOWN")).thenReturn(false);

        assertThatThrownBy(() -> productService.setVisibility("UNKNOWN", false))
                .isInstanceOf(ProductService.ProductNotFoundException.class);
    }

    @Test
    @DisplayName("Known product id calls mongoTemplate.updateFirst")
    void knownId_callsUpdate() {
        when(productRepository.existsById("FIX-001")).thenReturn(true);

        productService.setVisibility("FIX-001", false);

        verify(mongoTemplate, times(1)).updateFirst(any(), any(), eq(Product.class));
    }
}
