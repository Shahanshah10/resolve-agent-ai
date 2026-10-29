package com.shah.codeagent.config;

import com.mongodb.client.MongoDatabase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration
public class MongoDatabaseVerifier {

    private static final Logger log = LoggerFactory.getLogger(MongoDatabaseVerifier.class);

    @Bean
    ApplicationRunner verifyMongoDatabase(
            MongoTemplate mongoTemplate,
            CodeAgentProperties properties) {

        return args -> {
            MongoDatabase selectedDatabase = mongoTemplate.getDb();
            String actualDatabase = selectedDatabase.getName();
            String expectedDatabase = properties.expectedMongoDatabase();

            if (!expectedDatabase.equals(actualDatabase)) {
                throw new IllegalStateException(
                        "MongoDB database mismatch. Expected '%s' but MongoTemplate selected '%s'. "
                                .formatted(expectedDatabase, actualDatabase)
                                + "Check spring.mongodb.uri and code-agent.expected-mongo-database.");
            }

            // Forces a server round trip so a bad connection or missing permission fails at startup.
            selectedDatabase.runCommand(new org.bson.Document("ping", 1));
            log.info("MongoDB connection verified. Selected database='{}'", actualDatabase);
        };
    }
}
