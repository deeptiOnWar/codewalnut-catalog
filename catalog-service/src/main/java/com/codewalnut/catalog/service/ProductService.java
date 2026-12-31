package com.codewalnut.catalog.service;

import com.codewalnut.catalog.dto.ProductDto;
import com.codewalnut.catalog.dto.SearchResponse;
import com.codewalnut.catalog.model.Product;
import com.codewalnut.catalog.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService {

    private static final List<String> VALID_CATEGORIES = List.of("TOOLS", "OFFICE", "ELECTRONICS");

    private final MongoTemplate mongoTemplate;
    private final ProductRepository productRepository;

    public SearchResponse search(String q, String category, int page, int size) {
        // Normalise query: trim and lowercase (Locale.ROOT as spec requires)
        String normalizedQ = (q == null ? "" : q.trim().toLowerCase(Locale.ROOT));

        // Validate category (case-sensitive exact match per spec)
        String normalizedCategory = (category == null ? "" : category.trim());
        if (!normalizedCategory.isEmpty() && !VALID_CATEGORIES.contains(normalizedCategory)) {
            throw new IllegalArgumentException("Invalid category: " + normalizedCategory);
        }

        // Always restrict to active products
        Criteria criteria = Criteria.where("active").is(true);

        if (!normalizedQ.isEmpty()) {
            // Literal prefix match — Pattern.quote prevents any regex injection from user input
            String escaped = "^" + Pattern.quote(normalizedQ);
            criteria = criteria.and("nameKey").regex(escaped);
        }

        if (!normalizedCategory.isEmpty()) {
            criteria = criteria.and("category").is(normalizedCategory);
        }

        Sort sort = Sort.by(Sort.Order.asc("nameKey"), Sort.Order.asc("_id"));

        // Count before pagination (exact total per spec)
        long total = mongoTemplate.count(new Query(criteria), Product.class);
        int totalPages = (total == 0) ? 0 : (int) Math.ceil((double) total / size);

        // Paginated fetch — sorting and pagination applied in MongoDB, not in Java
        Query pageQuery = new Query(criteria)
                .with(sort)
                .skip((long) page * size)
                .limit(size);
        List<Product> products = mongoTemplate.find(pageQuery, Product.class);

        List<ProductDto> items = products.stream()
                .map(p -> new ProductDto(p.getId(), p.getName(), p.getCategory(), p.getPriceCents()))
                .collect(Collectors.toList());

        return new SearchResponse(items, page, size, total, totalPages);
    }

    public void setVisibility(String id, boolean active) {
        if (!productRepository.existsById(id)) {
            throw new ProductNotFoundException(id);
        }
        Query query = new Query(Criteria.where("_id").is(id));
        Update update = new Update().set("active", active);
        mongoTemplate.updateFirst(query, update, Product.class);
    }

    public static class ProductNotFoundException extends RuntimeException {
        public ProductNotFoundException(String id) {
            super("Product not found: " + id);
        }
    }
}
