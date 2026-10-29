package com.shah.codeagent.approval.service;

import com.shah.codeagent.approval.config.ApprovalProperties;
import jakarta.mail.internet.MimeMessage;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;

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
        String link = properties.publicBaseUrl() + "/api/v1/approvals/" + approvalId;
        String text = render("templates/approval-email.txt", reviewerName, proposalId, title, patchHash, link, rawToken);
        String html = render("templates/approval-email.html", reviewerName, proposalId, title, patchHash, link, rawToken);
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

    private String render(String path, String reviewer, String proposalId, String title, String hash, String link, String rawToken) {
        try {
            String template = StreamUtils.copyToString(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8);
            return template.replace("{{reviewer}}", escape(reviewer)).replace("{{proposalId}}", escape(proposalId))
                    .replace("{{title}}", escape(title)).replace("{{patchHash}}", escape(hash))
                    .replace("{{approvalLink}}", escape(link)).replace("{{token}}", escape(rawToken));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to load approval email template.", ex);
        }
    }

    private String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
