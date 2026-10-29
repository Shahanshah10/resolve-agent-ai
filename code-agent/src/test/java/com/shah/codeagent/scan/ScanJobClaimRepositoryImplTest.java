package com.shah.codeagent.scan;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

class ScanJobClaimRepositoryImplTest {
    @Test
    void atomicallyClaimsNextJobAndReturnsUpdatedEntity() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        ScanJob claimed = new ScanJob("repo-1", "key", "MANUAL", null, Instant.now());
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(ScanJob.class))).thenReturn(claimed);
        ScanJobClaimRepositoryImpl repository = new ScanJobClaimRepositoryImpl(mongo);

        assertSame(claimed, repository.claimNext("worker-1", Instant.now(), Instant.now().plusSeconds(120)));

        verify(mongo).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(ScanJob.class));
    }

    @Test
    void returnsNullWhenNoJobIsClaimable() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(ScanJob.class))).thenReturn(null);

        assertNull(new ScanJobClaimRepositoryImpl(mongo)
                .claimNext("worker-1", Instant.now(), Instant.now().plusSeconds(120)));
    }
}
