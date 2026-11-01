package com.shah.codeagent.approval.service;

import com.shah.codeagent.approval.config.ApprovalProperties;
import com.shah.codeagent.approval.domain.*;
import com.shah.codeagent.approval.persistence.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HexFormat;
import java.util.Map;

@Service
public class ApprovalWorkflowService {
    private static final Logger log = LoggerFactory.getLogger(ApprovalWorkflowService.class);
    private final PatchProposalRepository proposals;
    private final ApprovalRequestRepository approvals;
    private final ApprovalAuditRepository audits;
    private final ApprovalProperties properties;
    private final ApprovalEmailService emailService;
    private final MongoTemplate mongoTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    public ApprovalWorkflowService(PatchProposalRepository proposals, ApprovalRequestRepository approvals,
                                   ApprovalAuditRepository audits, ApprovalProperties properties,
                                   ApprovalEmailService emailService, MongoTemplate mongoTemplate) {
        this.proposals = proposals;
        this.approvals = approvals;
        this.audits = audits;
        this.properties = properties;
        this.emailService = emailService;
        this.mongoTemplate = mongoTemplate;
    }

    public PatchProposal createProposal(String repositoryId, String title, String patchContent, String createdBy) {
        return createProposal(repositoryId, null, null, title, patchContent, createdBy);
    }

    public PatchProposal createProposal(String repositoryId, String issueId, String sourceRevision,
                                        String title, String patchContent, String createdBy) {
        return createProposal(repositoryId, issueId, sourceRevision, title, patchContent, createdBy, null);
    }

    public PatchProposal createProposal(String repositoryId, String issueId, String sourceRevision,
                                        String title, String patchContent, String createdBy, String aiExplanation) {
        return createProposal(repositoryId, issueId, sourceRevision, title, patchContent, createdBy, aiExplanation, null);
    }

    public PatchProposal createProposal(String repositoryId, String issueId, String sourceRevision,
                                        String title, String patchContent, String createdBy, String aiExplanation,
                                        String reviewerComment) {
        return createProposal(repositoryId, issueId, sourceRevision, title, patchContent, createdBy,
                aiExplanation, reviewerComment, null);
    }

    public PatchProposal createProposal(String repositoryId, String issueId, String sourceRevision,
                                        String title, String patchContent, String createdBy, String aiExplanation,
                                        String reviewerComment, ProposalNotificationBatch notificationBatch) {
        Map<String, String> reviewers = properties.reviewerDirectory();
        if (reviewers.isEmpty()) throw new IllegalStateException("No authorized reviewers are configured.");
        String patchHash = sha256(patchContent);
        PatchProposal draft = new PatchProposal(repositoryId, issueId, sourceRevision, title,
                patchContent, patchHash, createdBy, Instant.now());
        draft.setAiExplanation(aiExplanation);
        PatchProposal proposal = proposals.save(draft);
        for (Map.Entry<String, String> reviewer : reviewers.entrySet()) {
            String rawToken = newToken();
            Instant now = Instant.now();
            ApprovalRequest request = approvals.save(new ApprovalRequest(proposal.getId(), reviewer.getKey(), reviewer.getValue(),
                    sha256(rawToken), proposal.getPatchHash(), now.plus(properties.tokenTtl()), now));
            if (notificationBatch == null) {
                emailService.sendApprovalRequest(reviewer.getValue(), reviewer.getKey(), proposal.getId(), proposal.getTitle(),
                        proposal.getPatchHash(), rawToken, request.getId(), reviewerComment);
            } else {
                notificationBatch.add(reviewer.getKey(), reviewer.getValue(),
                        new ApprovalEmailService.ApprovalEmailItem(proposal.getId(), proposal.getTitle(),
                                proposal.getPatchHash(), request.getId(), rawToken, reviewerComment));
            }
        }
        log.info("workflow_event action=patch_generation outcome=proposal_created proposalId={} repositoryId={} issueId={} correlationId={}",
                proposal.getId(), repositoryId, issueId, MDC.get("correlationId"));
        return proposal;
    }

    public ProposalNotificationBatch newProposalNotificationBatch() {
        return new ProposalNotificationBatch();
    }

    public void sendProposalNotifications(ProposalNotificationBatch notificationBatch) {
        for (Map.Entry<String, ReviewerNotifications> entry : notificationBatch.notifications().entrySet()) {
            ReviewerNotifications notifications = entry.getValue();
            emailService.sendApprovalBatchRequest(notifications.email(), entry.getKey(), notifications.items());
        }
        notificationBatch.markSent();
    }

    public static final class ProposalNotificationBatch {
        private final Map<String, ReviewerNotifications> notifications = new LinkedHashMap<>();
        private boolean sent;

        private void add(String username, String email, ApprovalEmailService.ApprovalEmailItem item) {
            if (sent) throw new IllegalStateException("Proposal notification batch has already been sent.");
            ReviewerNotifications reviewer = notifications.computeIfAbsent(username,
                    ignored -> new ReviewerNotifications(email, new ArrayList<>()));
            reviewer.items().add(item);
        }

        private Map<String, ReviewerNotifications> notifications() {
            if (sent) throw new IllegalStateException("Proposal notification batch has already been sent.");
            return notifications;
        }

        private void markSent() {
            sent = true;
        }
    }

    private record ReviewerNotifications(String email, List<ApprovalEmailService.ApprovalEmailItem> items) {
    }

    public ApprovalRequest decide(String approvalId, String rawToken, String authenticatedUsername,
                                  ApprovalDecision decision, String comment) {
        Map<String, String> directory = properties.reviewerDirectory();
        String configuredEmail = directory.get(authenticatedUsername);
        if (configuredEmail == null)
            throw new org.springframework.security.access.AccessDeniedException("Authenticated user is not an authorized reviewer.");
        ApprovalRequest current = approvals.findById(approvalId).orElseThrow(ApprovalNotFoundException::new);
        String suppliedHash = sha256(rawToken);
        if (!constantTimeEquals(current.getTokenHash(), suppliedHash)) throw new InvalidApprovalTokenException();
        if (!current.getReviewerUsername().equals(authenticatedUsername)
                || !current.getReviewerEmail().equalsIgnoreCase(configuredEmail)) {
            throw new org.springframework.security.access.AccessDeniedException("Approval token is assigned to a different reviewer.");
        }

        if ("DECIDED".equals(current.getStatus())) {
            if (current.getDecision() == decision) {
                // Idempotent retry also repairs an audit write lost after the atomic decision update.
                PatchProposal alreadyDecidedProposal = proposals.findById(current.getProposalId())
                        .orElseThrow(ProposalNotFoundException::new);
                ensureAudit(current, alreadyDecidedProposal, configuredEmail, comment);
                refreshProposalStatus(alreadyDecidedProposal);
                log.info("workflow_event action=approval outcome=idempotent proposalId={} decision={} correlationId={}",
                        current.getProposalId(), decision, MDC.get("correlationId"));
                return current;
            }
            throw new ApprovalConflictException("This approval has already been decided differently.");
        }
        Instant now = Instant.now();
        if (!current.getExpiresAt().isAfter(now)) throw new ExpiredApprovalTokenException();
        PatchProposal proposal = proposals.findById(current.getProposalId()).orElseThrow(ProposalNotFoundException::new);
        if (!constantTimeEquals(current.getPatchHash(), proposal.getPatchHash())
                || !constantTimeEquals(current.getPatchHash(), sha256(proposal.getPatchContent()))) {
            throw new ApprovalConflictException("The proposed patch changed after the approval request was created.");
        }

        Query query = Query.query(Criteria.where("_id").is(approvalId).and("status").is("PENDING")
                .and("tokenHash").is(suppliedHash).and("reviewerUsername").is(authenticatedUsername)
                .and("expiresAt").gt(now).and("patchHash").is(proposal.getPatchHash()));
        Update update = new Update().set("status", "DECIDED").set("decision", decision)
                .set("decisionComment", comment).set("usedAt", now).set("decidedAt", now);
        ApprovalRequest decided = mongoTemplate.findAndModify(query, update,
                FindAndModifyOptions.options().returnNew(true), ApprovalRequest.class);
        if (decided == null) {
            ApprovalRequest latest = approvals.findById(approvalId).orElseThrow(ApprovalNotFoundException::new);
            if ("DECIDED".equals(latest.getStatus()) && latest.getDecision() == decision
                    && latest.getReviewerUsername().equals(authenticatedUsername)
                    && constantTimeEquals(latest.getTokenHash(), suppliedHash)) {
                ensureAudit(latest, proposal, configuredEmail, comment);
                refreshProposalStatus(proposal);
                return latest;
            }
            throw new ApprovalConflictException("Approval is expired, consumed, or has changed; reload its status.");
        }
        ensureAudit(decided, proposal, configuredEmail, comment);
        refreshProposalStatus(proposal);
        log.info("workflow_event action=approval outcome=decided proposalId={} decision={} correlationId={}",
                proposal.getId(), decision, MDC.get("correlationId"));
        return decided;
    }

    public ApprovalRequest getApproval(String approvalId, String authenticatedUsername) {
        ApprovalRequest request = approvals.findById(approvalId).orElseThrow(ApprovalNotFoundException::new);
        if (!request.getReviewerUsername().equals(authenticatedUsername)
                || !properties.reviewerDirectory().containsKey(authenticatedUsername)) {
            throw new org.springframework.security.access.AccessDeniedException("Approval belongs to a different reviewer.");
        }
        return request;
    }


    private void ensureAudit(ApprovalRequest request, PatchProposal proposal, String email, String comment) {
        if (audits.existsByApprovalRequestId(request.getId())) return;
        try {
            audits.save(new ApprovalAuditEvent(request.getId(), proposal.getId(), request.getReviewerUsername(),
                    email, request.getPatchHash(), request.getDecision(),
                    comment == null ? request.getDecisionComment() : comment,
                    request.getDecidedAt() == null ? Instant.now() : request.getDecidedAt()));
        } catch (DuplicateKeyException ignored) {
            // Unique approvalRequestId makes concurrent audit retries idempotent.
        }
    }

    private void refreshProposalStatus(PatchProposal proposal) {
        var requests = approvals.findByProposalId(proposal.getId());
        if (requests.stream().anyMatch(a -> a.getDecision() == ApprovalDecision.REJECT)) {
            proposal.setStatus("REJECTED");
        } else if (!requests.isEmpty() && requests.stream().allMatch(a -> a.getDecision() == ApprovalDecision.APPROVE)) {
            proposal.setStatus("APPROVED");
        } else {
            proposal.setStatus("PENDING_APPROVAL");
        }
        proposals.save(proposal);
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    public static class ApprovalNotFoundException extends RuntimeException {
    }

    public static class ProposalNotFoundException extends RuntimeException {
    }

    public static class InvalidApprovalTokenException extends RuntimeException {
    }

    public static class ExpiredApprovalTokenException extends RuntimeException {
    }

    public static class ApprovalConflictException extends RuntimeException {
        public ApprovalConflictException(String message) {
            super(message);
        }
    }
}
