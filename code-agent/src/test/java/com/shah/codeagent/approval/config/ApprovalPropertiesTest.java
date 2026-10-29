package com.shah.codeagent.approval.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ApprovalPropertiesTest {
    @Test
    void normalizesBaseUrlAndParsesReviewerAllowlist() {
        ApprovalProperties properties = new ApprovalProperties(
                " reviewer=reviewer@example.com,admin=admin@example.org, ",
                Duration.ofDays(7), "https://codeagent.example///");

        assertEquals("https://codeagent.example", properties.publicBaseUrl());
        assertEquals(Duration.ofDays(7), properties.tokenTtl());
        assertEquals(Map.of("reviewer", "reviewer@example.com", "admin", "admin@example.org"),
                properties.reviewerDirectory());
        assertThrows(UnsupportedOperationException.class,
                () -> properties.reviewerDirectory().put("other", "other@example.com"));
    }

    @Test
    void usesDefaultsForNullOrBlankConfiguration() {
        ApprovalProperties defaults = new ApprovalProperties(null, null, null);
        assertEquals("", defaults.reviewers());
        assertEquals(Duration.ofHours(24), defaults.tokenTtl());
        assertEquals("http://localhost:8080", defaults.publicBaseUrl());
        assertTrue(defaults.reviewerDirectory().isEmpty());

        ApprovalProperties blankUrl = new ApprovalProperties("", Duration.ofSeconds(1), " \t");
        assertEquals("http://localhost:8080", blankUrl.publicBaseUrl());
    }

    @Test
    void rejectsUnsupportedTokenLifetimes() {
        assertThrows(IllegalArgumentException.class,
                () -> new ApprovalProperties("", Duration.ZERO, "http://localhost"));
        assertThrows(IllegalArgumentException.class,
                () -> new ApprovalProperties("", Duration.ofNanos(-1), "http://localhost"));
        assertThrows(IllegalArgumentException.class,
                () -> new ApprovalProperties("", Duration.ofDays(7).plusSeconds(1), "http://localhost"));
    }

    @Test
    void rejectsMalformedReviewerEntriesAndEmails() {
        assertThrows(IllegalStateException.class,
                () -> new ApprovalProperties("missing-separator", null, null).reviewerDirectory());
        assertThrows(IllegalStateException.class,
                () -> new ApprovalProperties("reviewer=", null, null).reviewerDirectory());
        assertThrows(IllegalStateException.class,
                () -> new ApprovalProperties(" =reviewer@example.com", null, null).reviewerDirectory());
        assertThrows(IllegalStateException.class,
                () -> new ApprovalProperties("reviewer=not-an-email", null, null).reviewerDirectory());
    }

    @Test
    void laterDuplicateReviewerEntryReplacesEarlierOne() {
        ApprovalProperties properties = new ApprovalProperties(
                "reviewer=old@example.com,reviewer=new@example.com", null, null);
        assertEquals(Map.of("reviewer", "new@example.com"), properties.reviewerDirectory());
    }
}
