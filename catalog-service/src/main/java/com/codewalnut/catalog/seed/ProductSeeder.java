package com.codewalnut.catalog.seed;

import com.codewalnut.catalog.model.Product;
import com.codewalnut.catalog.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class ProductSeeder implements ApplicationRunner {

    private static final String[] CATEGORIES = {"TOOLS", "OFFICE", "ELECTRONICS"};
    private static final int TOTAL_EXPECTED = 50_007;
    private static final int BATCH_SIZE = 1_000;

    private final ProductRepository productRepository;
    private final MongoTemplate mongoTemplate;

    @Override
    public void run(ApplicationArguments args) {
        long count = productRepository.count();
        if (count >= TOTAL_EXPECTED) {
            log.info("Products already seeded ({} documents), skipping.", count);
            return;
        }

        log.info("Seeding products (this may take a moment)...");
        productRepository.deleteAll();

        // 7 deterministic fixtures required by the spec
        List<Product> fixtures = List.of(
            new Product("FIX-001", "Alpha Drill",    "alpha drill",    "TOOLS",       10000, true),
            new Product("FIX-002", "Alpha Drill",    "alpha drill",    "TOOLS",       12000, true),
            new Product("FIX-003", "Alpha Driver",   "alpha driver",   "TOOLS",       15000, true),
            new Product("FIX-004", "Alpha Hidden",   "alpha hidden",   "TOOLS",        9000, false),
            new Product("FIX-005", "A+B Adapter",    "a+b adapter",    "ELECTRONICS",  5000, true),
            new Product("FIX-006", "AB Adapter",     "ab adapter",     "ELECTRONICS",  4500, true),
            new Product("FIX-007", "Alpha Notebook", "alpha notebook", "OFFICE",      25000, true)
        );
        productRepository.saveAll(fixtures);

        // 50,000 generated items inserted in batches for performance
        List<Product> batch = new ArrayList<>(BATCH_SIZE);
        for (int i = 1; i <= 50_000; i++) {
            String id       = String.format("GEN-%05d", i);
            String name     = "Item " + i;
            String nameKey  = "item " + i;
            String category = CATEGORIES[(i - 1) % 3];
            int priceCents  = 1000 + (i % 10_000);
            batch.add(new Product(id, name, nameKey, category, priceCents, true));

            if (batch.size() == BATCH_SIZE) {
                mongoTemplate.insertAll(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            mongoTemplate.insertAll(batch);
        }

        log.info("Seeding complete. Total products: {}", productRepository.count());
    }
}
