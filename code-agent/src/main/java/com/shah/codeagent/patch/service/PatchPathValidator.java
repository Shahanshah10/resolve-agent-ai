package com.shah.codeagent.patch.service;

import org.eclipse.jgit.patch.Patch;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates every path named by a unified Git diff before it reaches Git.
 */
@Component
public class PatchPathValidator {
    private static final Pattern DIFF = Pattern.compile("^diff --git a/(.+) b/(.+)$");
    private static final Set<String> PROTECTED_EXACT = Set.of(".gitmodules", ".gitconfig", "CODEOWNERS", ".github/CODEOWNERS");

    public Set<String> validate(String patch) {
        if (patch == null || patch.isBlank()) throw new UnsafePatchException("Patch is empty.");
        if (patch.indexOf('\0') >= 0) throw new UnsafePatchException("NUL bytes are forbidden.");
        validateFormat(patch);
        Set<String> paths = new LinkedHashSet<>();
        for (String line : patch.split("\\R")) {
            Matcher matcher = DIFF.matcher(line);
            if (matcher.matches()) {
                validatePath(matcher.group(1));
                validatePath(matcher.group(2));
                paths.add(matcher.group(1));
                paths.add(matcher.group(2));
            }
            if (line.startsWith("GIT binary patch") || line.startsWith("Binary files ")) {
                throw new UnsafePatchException("Binary patches are not accepted; provide a text unified diff.");
            }
            if (line.matches("^(new|old)( file)? mode 120000$")) {
                throw new UnsafePatchException("Symlink changes are not accepted.");
            }
        }
        if (paths.isEmpty())
            throw new UnsafePatchException("Patch must contain at least one 'diff --git' file header.");
        return Collections.unmodifiableSet(paths);
    }

    private static void validateFormat(String patchText) {
        Patch parsed = new Patch();
        try {
            parsed.parse(new ByteArrayInputStream(patchText.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException exception) {
            throw new UnsafePatchException("Patch could not be parsed as a unified diff.");
        }
        if (!parsed.getErrors().isEmpty()) {
            throw new UnsafePatchException("Patch contains a malformed unified diff hunk.");
        }
    }

    private void validatePath(String raw) {
        if (raw == null || raw.isBlank() || raw.startsWith("/") || raw.startsWith("~")
                || raw.contains("\\") || raw.matches("^[A-Za-z]:.*") || raw.indexOf('%') >= 0) {
            throw new UnsafePatchException("Absolute, encoded, or platform-specific paths are forbidden.");
        }
        String[] segments = raw.split("/", -1);
        for (String segment : segments) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")) {
                throw new UnsafePatchException("Path traversal or empty path segment detected.");
            }
        }
        String normalized = String.join("/", segments);
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (lower.equals(".git") || lower.startsWith(".git/") || lower.contains("/.git/")) {
            throw new UnsafePatchException("Git metadata cannot be modified.");
        }
        if (lower.startsWith(".github/workflows/") || lower.equals(".github/workflows")) {
            throw new UnsafePatchException("Workflow files are protected from automated patching.");
        }
        if (lower.equals(".codeagent-approved.patch") || lower.startsWith(".codeagent-internal/")) {
            throw new UnsafePatchException("CodeAgent temporary/internal paths are protected.");
        }
        if (PROTECTED_EXACT.contains(normalized) || lower.equals(".gitmodules")) {
            throw new UnsafePatchException("Protected repository configuration cannot be modified.");
        }
    }

    public static class UnsafePatchException extends RuntimeException {
        public UnsafePatchException(String message) {
            super(message);
        }
    }
}
