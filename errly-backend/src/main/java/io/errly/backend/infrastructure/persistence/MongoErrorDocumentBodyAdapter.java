package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentBodyPort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class MongoErrorDocumentBodyAdapter implements ErrorDocumentBodyPort {

    private static final int BODY_WINDOW_SIZE = 5;
    private final MongoTemplate mongoTemplate;

    public MongoErrorDocumentBodyAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void pushOutboundBody(String documentId, String body) {
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(documentId)),
            new Update().push("outboundRequestBodies").slice(-BODY_WINDOW_SIZE).each(body),
            ErrorDocument.class
        );
    }

    @Override
    public void pushInboundBody(String documentId, String body) {
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(documentId)),
            new Update().push("inboundRequestBodies").slice(-BODY_WINDOW_SIZE).each(body),
            ErrorDocument.class
        );
    }

    @Override
    public void updateBodyPatternAnalysis(String documentId, String analysis) {
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(documentId)),
            Update.update("bodyPatternAnalysis", analysis),
            ErrorDocument.class
        );
    }
}
