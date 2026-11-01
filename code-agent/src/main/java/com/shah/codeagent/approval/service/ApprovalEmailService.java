package com.shah.codeagent.approval.service;

import com.shah.codeagent.approval.config.ApprovalProperties;
import jakarta.mail.internet.MimeMessage;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Service
public class ApprovalEmailService {
    private final JavaMailSender mailSender;
    private final ApprovalProperties properties;

    public ApprovalEmailService(JavaMailSender mailSender, ApprovalProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    public void sendApprovalRequest(String email, String reviewerName, String proposalId, String title,
                                    String patchHash, String rawToken, String approvalId) {
        sendApprovalRequest(email, reviewerName, proposalId, title, patchHash, rawToken, approvalId, null);
    }

    public void sendApprovalRequest(String email, String reviewerName, String proposalId, String title,
                                    String patchHash, String rawToken, String approvalId, String reviewerComment) {
        String link = properties.publicBaseUrl() + "/api/v1/approvals/" + approvalId;
        String text = render("templates/approval-email.txt", reviewerName, proposalId, title, patchHash, link, rawToken,
                reviewerComment);
        String html = render("templates/approval-email.html", reviewerName, proposalId, title, patchHash, link, rawToken,
                reviewerComment);
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setTo(email);
            helper.setSubject("CodeAgent AI review required: " + title);
            helper.setText(text, html);
            mailSender.send(message);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to send approval notification email.", ex);
        }
    }

    public void sendApprovalBatchRequest(String email, String reviewerName, List<ApprovalEmailItem> approvals) {
        if (approvals == null || approvals.isEmpty()) {
            throw new IllegalArgumentException("At least one approval is required for a batch email.");
        }
        String textItems = approvals.stream().map(this::renderTextItem).collect(java.util.stream.Collectors.joining("\n"));
        String htmlItems = approvals.stream().map(this::renderHtmlItem).collect(java.util.stream.Collectors.joining());
        String text = renderBatch("templates/approval-batch-email.txt", reviewerName, approvals.size(), textItems);
        String html = renderBatch("templates/approval-batch-email.html", reviewerName, approvals.size(), htmlItems);
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setTo(email);
            helper.setSubject("CodeAgent AI review required: " + approvals.size() + " patch proposal(s)");
            helper.setText(text, html);
            mailSender.send(message);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to send approval notification email.", ex);
        }
    }

    private String renderTextItem(ApprovalEmailItem item) {
        return "Title: " + escape(item.title()) + "\n"
                + "Proposal: " + escape(item.proposalId()) + "\n"
                + "Patch SHA-256: " + escape(item.patchHash()) + "\n"
                + (item.reviewerComment() == null || item.reviewerComment().isBlank()
                ? "" : "Reviewer comment: " + escape(item.reviewerComment()) + "\n")
                + "Review details: " + escape(approvalLink(item.approvalId())) + "\n"
                + "One-time approval token (submit in the POST request body, never in a URL): "
                + escape(item.rawToken()) + "\n";
    }

    private String renderHtmlItem(ApprovalEmailItem item) {
        return "<li><strong>Title:</strong> " + escape(item.title())
                + "<br><strong>Proposal:</strong> " + escape(item.proposalId())
                + "<br><strong>Patch SHA-256:</strong> <code>" + escape(item.patchHash()) + "</code>"
                + (item.reviewerComment() == null || item.reviewerComment().isBlank() ? ""
                : "<br><strong>Reviewer comment:</strong> " + escape(item.reviewerComment()))
                + "<br><a href=\"" + escape(approvalLink(item.approvalId())) + "\">Open review details</a>"
                + "<br><strong>One-time approval token</strong> (submit in the POST request body, never in a URL): "
                + "<code>" + escape(item.rawToken()) + "</code></li>";
    }

    private String approvalLink(String approvalId) {
        return properties.publicBaseUrl() + "/api/v1/approvals/" + approvalId;
    }

    private String renderBatch(String path, String reviewer, int count, String items) {
        try {
            String template = StreamUtils.copyToString(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8);
            return template.replace("{{reviewer}}", escape(reviewer)).replace("{{count}}", Integer.toString(count))
                    .replace("{{items}}", items);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to load approval email template.", ex);
        }
    }

    private String render(String path, String reviewer, String proposalId, String title, String hash, String link,
                          String rawToken, String reviewerComment) {
        try {
            String template = StreamUtils.copyToString(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8);
            return template.replace("{{reviewer}}", escape(reviewer)).replace("{{proposalId}}", escape(proposalId))
                    .replace("{{title}}", escape(title)).replace("{{patchHash}}", escape(hash))
                    .replace("{{approvalLink}}", escape(link)).replace("{{token}}", escape(rawToken))
                    .replace("{{reviewCommentSection}}", reviewerComment == null || reviewerComment.isBlank()
                            ? "" : path.endsWith(".html")
                            ? "<li><strong>Reviewer comment:</strong> " + escape(reviewerComment) + "</li>"
                            : "Reviewer comment: " + escape(reviewerComment) + "\n");
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to load approval email template.", ex);
        }
    }

    private String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    public record ApprovalEmailItem(String proposalId, String title, String patchHash, String approvalId,
                                    String rawToken, String reviewerComment) {
    }
}
