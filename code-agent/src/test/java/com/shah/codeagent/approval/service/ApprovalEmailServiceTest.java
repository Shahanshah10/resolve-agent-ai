package com.shah.codeagent.approval.service;

import com.shah.codeagent.approval.config.ApprovalProperties;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import java.io.IOException;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApprovalEmailServiceTest {
    @Test
    void rendersAndSendsEscapedMultipartApprovalMessage() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        ApprovalProperties properties = new ApprovalProperties("", null, "https://review.example///");
        ApprovalEmailService service = new ApprovalEmailService(sender, properties);

        service.sendApprovalRequest("reviewer@example.com", "<Reviewer & Co>", "proposal-1",
                "Fix <script>", "hash&value", "token'\"<>&", "approval-1", "Please check <input> & validate.");

        verify(sender).send(message);
        assertEquals("reviewer@example.com", message.getRecipients(Message.RecipientType.TO)[0].toString());
        assertEquals("CodeAgent AI review required: Fix <script>", message.getSubject());
        String content = textContent(message.getContent());
        assertTrue(content.contains("&lt;Reviewer &amp; Co&gt;"));
        assertTrue(content.contains("Fix &lt;script&gt;"));
        assertTrue(content.contains("hash&amp;value"));
        assertTrue(content.contains("https://review.example/api/v1/approvals/approval-1"));
        assertTrue(content.contains("token&#39;&quot;&lt;&gt;&amp;"));
        assertTrue(content.contains("Please check &lt;input&gt; &amp; validate."));
    }

    @Test
    void wrapsMailTransportFailureWithActionableServiceError() {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new IllegalStateException("mail server unavailable")).when(sender).send(any(MimeMessage.class));
        ApprovalEmailService service = new ApprovalEmailService(sender,
                new ApprovalProperties("", null, "http://localhost"));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.sendApprovalRequest("r@example.com", "reviewer", "proposal",
                        "title", "hash", "token", "approval"));
        assertEquals("Unable to send approval notification email.", error.getMessage());
        assertInstanceOf(IllegalStateException.class, error.getCause());
    }

    @Test
    void sendsOneEscapedEmailContainingAllBatchApprovals() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        ApprovalEmailService service = new ApprovalEmailService(sender,
                new ApprovalProperties("", null, "https://review.example"));

        service.sendApprovalBatchRequest("reviewer@example.com", "<Reviewer>",
                List.of(
                        new ApprovalEmailService.ApprovalEmailItem("proposal-1", "Fix <one>", "hash-1",
                                "approval-1", "token-1", "Check <this>"),
                        new ApprovalEmailService.ApprovalEmailItem("proposal-2", "Fix two", "hash-2",
                                "approval-2", "token-2", null)));

        verify(sender, times(1)).send(message);
        assertEquals("CodeAgent AI review required: 2 patch proposal(s)", message.getSubject());
        String content = textContent(message.getContent());
        assertTrue(content.contains("Hello &lt;Reviewer&gt;"));
        assertTrue(content.contains("Fix &lt;one&gt;"));
        assertTrue(content.contains("Check &lt;this&gt;"));
        assertTrue(content.contains("proposal-2"));
        assertTrue(content.contains("https://review.example/api/v1/approvals/approval-2"));
        assertTrue(content.contains("token-1"));
        assertTrue(content.contains("token-2"));
        assertFalse(content.contains("approval-1?token="));
    }

    private static String textContent(Object content) throws Exception {
        if (content instanceof String text) return text;
        if (content instanceof Multipart multipart) {
            StringBuilder result = new StringBuilder();
            for (int index = 0; index < multipart.getCount(); index++) {
                result.append(textContent(multipart.getBodyPart(index).getContent()));
            }
            return result.toString();
        }
        throw new IOException("Unexpected MIME content type: " + content.getClass().getName());
    }
}
