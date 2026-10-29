package com.shah.codeagent.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.data.mongodb.core.MongoTemplate;

class MongoDatabaseVerifierTest {
    private final MongoDatabaseVerifier verifier = new MongoDatabaseVerifier();

    @Test
    void verifiesExpectedDatabaseAndPingsMongo() throws Exception {
        MongoTemplate template = mock(MongoTemplate.class);
        MongoDatabase database = mock(MongoDatabase.class);
        when(template.getDb()).thenReturn(database);
        when(database.getName()).thenReturn("codeagent");
        CodeAgentProperties properties = new CodeAgentProperties("codeagent");

        verifier.verifyMongoDatabase(template, properties).run(mock(ApplicationArguments.class));

        verify(database).runCommand(new Document("ping", 1));
    }

    @Test
    void rejectsDatabaseNameMismatchBeforeSendingPing() {
        MongoTemplate template = mock(MongoTemplate.class);
        MongoDatabase database = mock(MongoDatabase.class);
        when(template.getDb()).thenReturn(database);
        when(database.getName()).thenReturn("wrong");

        IllegalStateException error = assertThrows(IllegalStateException.class, () ->
                verifier.verifyMongoDatabase(template, new CodeAgentProperties("expected"))
                        .run(mock(ApplicationArguments.class)));

        assertTrue(error.getMessage().contains("database mismatch"));
        verify(database, never()).runCommand(any(Document.class));
    }
}
