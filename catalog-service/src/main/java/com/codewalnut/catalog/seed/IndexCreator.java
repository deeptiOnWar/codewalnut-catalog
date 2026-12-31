package com.codewalnut.catalog.seed;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(1) // must run before ProductSeeder
@RequiredArgsConstructor
public class IndexCreator implements ApplicationRunner {

    private final MongoTemplate mongoTemplate;

    @Override
    public void run(ApplicationArguments args) {
        IndexOperations indexOps = mongoTemplate.indexOps("products");

        // Covers searches with no category filter: active → nameKey prefix → _id tie-break
        indexOps.ensureIndex(new CompoundIndexDefinition(
                new Document("active", 1).append("nameKey", 1).append("_id", 1)));

        // Covers searches with category filter: active → category → nameKey prefix → _id tie-break
        indexOps.ensureIndex(new CompoundIndexDefinition(
                new Document("active", 1).append("category", 1).append("nameKey", 1).append("_id", 1)));

        log.info("MongoDB compound indexes ensured on products collection.");
    }
}
