//package com.shah.codeagent.integration;
//
//import com.shah.codeagent.repository.domain.RepositoryRegistration;
//import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
//import com.shah.codeagent.scan.ScanJob;
//import com.shah.codeagent.scan.ScanJobRepository;
//import org.junit.jupiter.api.AfterEach;
//import org.junit.jupiter.api.Test;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.boot.test.context.SpringBootTest;
//import org.springframework.dao.DuplicateKeyException;
//import org.springframework.data.mongodb.core.MongoTemplate;
//import org.springframework.test.context.DynamicPropertyRegistry;
//import org.springframework.test.context.DynamicPropertySource;
//import org.testcontainers.mongodb.MongoDBContainer;
//import org.testcontainers.junit.jupiter.Container;
//import org.testcontainers.junit.jupiter.Testcontainers;
//
//import java.time.Instant;
//
//import static org.junit.jupiter.api.Assertions.assertThrows;
//
//@Testcontainers(disabledWithoutDocker = true)
//@SpringBootTest(properties = {
//        "code-agent.expected-mongo-database=code_agent_test",
//        "code-agent.security.username=integration-admin",
//        "code-agent.security.password=Integration-Test-Password-123!",
//        "code-agent.security.roles=DEVELOPER,REVIEWER,ADMIN",
//        "code-agent.github.webhook-secret=integration-test-webhook-secret",
//        "spring.mail.host=localhost",
//        "spring.mail.port=1025"
//        "spring.mail.port=1025"
//        "spring.mail.port=1025"
//})
//class MongoPersistenceIntegrationTest {
//    @Container
//    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:8.0");
//
//    @DynamicPropertySource
//    static void mongoProperties(DynamicPropertyRegistry registry) {
//        registry.add("spring.mongodb.uri", MONGO::getReplicaSetUrl);
//    }
//
//    @Autowired MongoTemplate mongoTemplate;
//    @Autowired RepositoryRegistrationRepository repositories;
//    @Autowired ScanJobRepository scanJobs;
//
//    @AfterEach
//    void cleanup() {
//        repositories.deleteAll();
//        scanJobs.deleteAll();
//    }
//
//    @Test
//    void mongoUsesExpectedDatabaseAndUniqueRepositoryIndexPreventsDuplicates() {
//        org.junit.jupiter.api.Assertions.assertEquals("code_agent_test", mongoTemplate.getDb().getName());
//        RepositoryRegistration first = new RepositoryRegistration(
//                "https://github.com/acme/payments", "acme", "payments", "main", true, null, Instant.now());
//        repositories.save(first);
//
//        RepositoryRegistration duplicate = new RepositoryRegistration(
//                "https://github.com/acme/payments", "acme", "payments", "main", true, null, Instant.now());
//        assertThrows(DuplicateKeyException.class, () -> repositories.save(duplicate));
//    }
//
//    @Test
//    void uniqueScanIdempotencyIndexPreventsDuplicateDurableJobs() {
//        Instant now = Instant.now();
//        scanJobs.save(new ScanJob("repo-1", "same-idempotency-key", "MANUAL", null, now));
//        assertThrows(DuplicateKeyException.class,
//                () -> scanJobs.save(new ScanJob("repo-1", "same-idempotency-key", "MANUAL", null, now)));
//    }
//}
