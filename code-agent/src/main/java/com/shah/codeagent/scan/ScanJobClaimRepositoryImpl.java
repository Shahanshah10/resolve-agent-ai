package com.shah.codeagent.scan;

import java.time.Instant;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class ScanJobClaimRepositoryImpl implements ScanJobClaimRepository {
    private final MongoTemplate mongoTemplate;

    public ScanJobClaimRepositoryImpl(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public ScanJob claimNext(String workerId, Instant now, Instant leaseUntil) {
        Criteria claimable = new Criteria().orOperator(
                new Criteria().andOperator(Criteria.where("status").is(ScanJobStatus.PENDING), new Criteria().orOperator(Criteria.where("retryAfter").is(null), Criteria.where("retryAfter").lte(now))),
                new Criteria().andOperator(Criteria.where("status").is(ScanJobStatus.PROCESSING), Criteria.where("lockedUntil").lt(now)));
        Query query = new Query(claimable).with(org.springframework.data.domain.Sort.by("createdAt").ascending());
        Update update = new Update().set("status", ScanJobStatus.PROCESSING).set("workerId", workerId)
                .set("lockedUntil", leaseUntil).set("updatedAt", now).inc("attempts", 1);
        return mongoTemplate.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), ScanJob.class);
    }
}
