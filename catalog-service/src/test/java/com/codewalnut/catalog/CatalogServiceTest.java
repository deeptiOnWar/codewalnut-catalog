package com.codewalnut.catalog;

import com.codewalnut.catalog.model.Product;
import com.codewalnut.catalog.service.CatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CatalogServiceTest {

    private MongoTemplate mongo;
    private CatalogService service;

    @BeforeEach
    void setUp() {
        mongo = mock(MongoTemplate.class);
        service = new CatalogService(mongo);
    }

    @Test @DisplayName("Blank q matches all active — count is called")
    void blankQ_matchesAll() {
        when(mongo.count(any(Query.class), eq(Product.class))).thenReturn(3L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(List.of());
        assertThat(service.search("", "", 0, 20).total()).isEqualTo(3L);
    }

    @Test @DisplayName("Whitespace-only q is treated as blank")
    void whitespaceQ_treatedAsBlank() {
        when(mongo.count(any(Query.class), eq(Product.class))).thenReturn(2L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(List.of());
        assertThat(service.search("   ", "", 0, 20).total()).isEqualTo(2L);
    }

    @Test @DisplayName("q is trimmed and lowercased before Mongo query")
    void qNormalisedBeforeQuery() {
        var captor = org.mockito.ArgumentCaptor.forClass(org.springframework.data.mongodb.core.query.Query.class);
        when(mongo.count(captor.capture(), eq(Product.class))).thenReturn(0L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(List.of());
        service.search("  ALPHA  ", "", 0, 20);
        // The captured count query's criteria document should contain the normalised form
        String queryJson = captor.getValue().getQueryObject().toJson();
        assertThat(queryJson).contains("alpha");
        assertThat(queryJson).doesNotContain("ALPHA");
        assertThat(queryJson).doesNotContain("  ");
    }

    @Test @DisplayName("Pattern.quote is applied — regex metacharacters are literal")
    void patternQuoteApplied() {
        var captor = org.mockito.ArgumentCaptor.forClass(org.springframework.data.mongodb.core.query.Query.class);
        when(mongo.count(captor.capture(), eq(Product.class))).thenReturn(0L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(List.of());
        service.search("a+b", "", 0, 20);
        String queryJson = captor.getValue().getQueryObject().toJson();
        // Pattern.quote wraps in \Q...\E — verify the query does not treat + as a quantifier
        assertThat(queryJson).contains("\\Q");
        assertThat(queryJson).contains("\\E");
    }

    @Test @DisplayName("Invalid category throws 400")
    void invalidCategory_throws400() {
        assertThatThrownBy(() -> service.search("alpha", "TO", 0, 20))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Invalid category");
    }

    @Test @DisplayName("Valid categories do not throw and apply category filter")
    void validCategories_ok() {
        for (String cat : List.of("TOOLS", "OFFICE", "ELECTRONICS")) {
            var captor = org.mockito.ArgumentCaptor.forClass(Query.class);
            when(mongo.count(captor.capture(), eq(Product.class))).thenReturn(0L);
            when(mongo.find(any(), eq(Product.class))).thenReturn(List.of());
            assertThatCode(() -> service.search("", cat, 0, 20)).doesNotThrowAnyException();
            String json = captor.getValue().getQueryObject().toJson();
            assertThat(json).contains(cat);
        }
    }

    @Test @DisplayName("total=3, size=2 → totalPages=2")
    void pagination_3_2() {
        when(mongo.count(any(Query.class), eq(Product.class))).thenReturn(3L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(List.of());
        assertThat(service.search("", "", 0, 2).totalPages()).isEqualTo(2L);
    }

    @Test @DisplayName("total=0 → totalPages=0")
    void pagination_0() {
        when(mongo.count(any(Query.class), eq(Product.class))).thenReturn(0L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(List.of());
        var r = service.search("", "", 0, 20);
        assertThat(r.totalPages()).isEqualTo(0L);
        assertThat(r.total()).isEqualTo(0L);
    }

    @Test @DisplayName("Negative page throws 400")
    void negativePage_throws() {
        assertThatThrownBy(() -> service.search("", "", -1, 20))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test @DisplayName("size=0 throws 400")
    void zeroSize_throws() {
        assertThatThrownBy(() -> service.search("", "", 0, 0))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test @DisplayName("q longer than 80 chars throws 400")
    void qTooLong_throws() {
        assertThatThrownBy(() -> service.search("a".repeat(81), "", 0, 20))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test @DisplayName("Unknown product id throws 404")
    void unknownId_throws404() {
        when(mongo.exists(any(Query.class), eq(Product.class))).thenReturn(false);
        assertThatThrownBy(() -> service.setVisibility("UNKNOWN", false))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    @Test @DisplayName("Known product id calls updateFirst")
    void knownId_callsUpdate() {
        when(mongo.exists(any(Query.class), eq(Product.class))).thenReturn(true);
        service.setVisibility("FIX-001", false);
        verify(mongo, times(1)).updateFirst(any(), any(), eq(Product.class));
    }
}
