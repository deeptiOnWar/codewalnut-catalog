package com.codewalnut.catalog.config;

import com.codewalnut.catalog.model.Product;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Slf4j
@Configuration
public class CatalogConfig {

    private static final String[] CATEGORIES = {"TOOLS", "OFFICE", "ELECTRONICS"};
    private static final int SEED_TARGET = 50_007;

    // Run index creation before seeding (Order 1 → Order 2)
    @Bean
    @Order(1)
    ApplicationRunner ensureIndexes(MongoTemplate mongo) {
        return args -> {
            var idx = mongo.indexOps("products");
            // Covers searches without category: active → nameKey → _id
            idx.ensureIndex(new CompoundIndexDefinition(
                    new Document("active", 1).append("nameKey", 1).append("_id", 1)));
            // Covers searches with category: active → category → nameKey → _id
            idx.ensureIndex(new CompoundIndexDefinition(
                    new Document("active", 1).append("category", 1).append("nameKey", 1).append("_id", 1)));
            log.info("MongoDB compound indexes ensured on products collection.");
        };
    }

    @Bean
    @Order(2)
    ApplicationRunner seedProducts(MongoTemplate mongo) {
        return args -> {
            boolean alreadySeeded = mongo.exists(
                new org.springframework.data.mongodb.core.query.Query(
                    org.springframework.data.mongodb.core.query.Criteria.where("_id").is("FIX-001")),
                Product.class);
            if (alreadySeeded) {
                long count = mongo.count(new org.springframework.data.mongodb.core.query.Query(), Product.class);
                log.info("Products already seeded ({} documents). Skipping.", count);
                return;
            }

            log.info("Seeding products (this may take a moment)...");

            // 7 explicit fixtures
            List<Product> fixtures = List.of(
                new Product("FIX-001", "Alpha Drill",    "alpha drill",    "TOOLS",       10000, true),
                new Product("FIX-002", "Alpha Drill",    "alpha drill",    "TOOLS",       12000, true),
                new Product("FIX-003", "Alpha Driver",   "alpha driver",   "TOOLS",        9000, true),
                new Product("FIX-004", "Alpha Hidden",   "alpha hidden",   "TOOLS",        8000, false),
                new Product("FIX-005", "A+B Adapter",    "a+b adapter",    "ELECTRONICS", 15000, true),
                new Product("FIX-006", "AB Adapter",     "ab adapter",     "ELECTRONICS", 11000, true),
                new Product("FIX-007", "Alpha Notebook", "alpha notebook", "OFFICE",      25000, true)
            );
            mongo.insertAll(fixtures);

            // 50,000 generated items
            Random rng = new Random(42);
            List<Product> batch = new ArrayList<>(500);
            for (int i = 1; i <= 50_000; i++) {
                String id   = "ITEM-" + String.format("%05d", i);
                String name = "Item " + i;
                String key  = name.toLowerCase(java.util.Locale.ROOT);
                String cat  = CATEGORIES[rng.nextInt(CATEGORIES.length)];
                int price   = 100 + rng.nextInt(99_900);
                batch.add(new Product(id, name, key, cat, price, true));
                if (batch.size() == 500) {
                    mongo.insertAll(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) mongo.insertAll(batch);

            log.info("Seeding complete. Total products: {}",
                    mongo.count(new org.springframework.data.mongodb.core.query.Query(), Product.class));
        };
    }
}
