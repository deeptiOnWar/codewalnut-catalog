package com.codewalnut.catalog.service;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import com.codewalnut.catalog.model.Product;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
public class CatalogService {

    private static final Set<String> VALID_CATEGORIES = Set.of("TOOLS", "OFFICE", "ELECTRONICS");
    private static final int MAX_Q_LENGTH   = 80;
    private static final int MAX_PAGE       = 1000;
    private static final int MAX_SIZE       = 100;
    private static final int MIN_SIZE       = 1;

    private final MongoTemplate mongo;

    public CatalogService(MongoTemplate mongo) { this.mongo = mongo; }

    public SearchResponse search(String q, String category, int page, int size) {
        // Validate page and size
        if (page < 0 || page > MAX_PAGE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be between 0 and " + MAX_PAGE);
        if (size < MIN_SIZE || size > MAX_SIZE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "size must be between " + MIN_SIZE + " and " + MAX_SIZE);

        // Normalise q: trim and lowercase with Locale.ROOT
        String normQ = (q == null ? "" : q.trim().toLowerCase(Locale.ROOT));
        if (normQ.length() > MAX_Q_LENGTH)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "q must not exceed " + MAX_Q_LENGTH + " characters after trimming");

        // Validate category — case-sensitive exact match
        String normCat = (category == null ? "" : category.trim());
        if (!normCat.isEmpty() && !VALID_CATEGORIES.contains(normCat))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid category: " + normCat);

        log.debug("Search — normQ='{}', category='{}', page={}, size={}", normQ, normCat, page, size);

        // Always restrict to active products
        Criteria criteria = Criteria.where("active").is(true);
        if (!normQ.isEmpty()) {
            // Pattern.quote makes regex characters literal — no injection from user input
            criteria = criteria.and("nameKey").regex("^" + Pattern.quote(normQ));
        }
        if (!normCat.isEmpty()) {
            criteria = criteria.and("category").is(normCat);
        }

        Sort sort = Sort.by(Sort.Order.asc("nameKey"), Sort.Order.asc("_id"));

        // Exact count before pagination (spec: total = matching active docs before pagination)
        long total = mongo.count(new Query(criteria), Product.class);
        long totalPages = total == 0 ? 0 : (long) Math.ceil((double) total / size);

        log.debug("Search result — total={}, totalPages={}", total, totalPages);

        // Pagination applied in MongoDB (skip/limit), not in Java
        Query pageQuery = new Query(criteria).with(sort).skip((long) page * size).limit(size);
        List<SearchResponse.ProductView> items = mongo.find(pageQuery, Product.class)
                .stream()
                .map(SearchResponse.ProductView::from)
                .toList();

        return new SearchResponse(items, page, size, total, totalPages);
    }

    public void setVisibility(String id, boolean active) {
        if (!mongo.exists(new Query(Criteria.where("_id").is(id)), Product.class)) {
            log.warn("Visibility update failed — product '{}' not found", id);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found: " + id);
        }
        mongo.updateFirst(
                new Query(Criteria.where("_id").is(id)),
                new Update().set("active", active),
                Product.class);
        log.info("Product '{}' visibility updated to active={}", id, active);
    }
}
