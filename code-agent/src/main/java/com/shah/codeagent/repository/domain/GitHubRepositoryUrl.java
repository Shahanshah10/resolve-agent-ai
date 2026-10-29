
package com.shah.codeagent.repository.domain;

import org.jspecify.annotations.NonNull;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Accepts only canonical GitHub HTTPS repository URLs.
 * Rejects credentials, redirects, and URL path tricks.
 */
public record GitHubRepositoryUrl(
        String owner,
        String repository,
        String canonicalUrl
) {
    private static final Pattern SEGMENT =
            Pattern.compile("[A-Za-z0-9_.-]{1,100}");

    public static GitHubRepositoryUrl parse(String input) {
        if (input == null || input.isBlank() || input.length() > 500) {
            throw new IllegalArgumentException(
                    "Repository URL is required and must be at most 500 characters."
            );
        }

        String[] parts = getParts(input);

        if (parts.length != 2
                || !SEGMENT.matcher(parts[0]).matches()
                || !SEGMENT.matcher(parts[1]).matches()
                || parts[0].equals(".") || parts[0].equals("..")
                || parts[1].equals(".") || parts[1].equals("..")) {
            throw new IllegalArgumentException(
                    "URL must identify exactly one GitHub repository: " +
                            "https://github.com/{owner}/{repo}."
            );
        }

        String owner = parts[0];
        String repo = parts[1];

        String canonicalUrl = "https://github.com/"
                + owner.toLowerCase(Locale.ROOT)
                + "/"
                + repo.toLowerCase(Locale.ROOT);

        return new GitHubRepositoryUrl(owner, repo, canonicalUrl);
    }

    private static String @NonNull [] getParts(String input) {
        final URI uri;

        try {
            uri = new URI(input.trim());
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException(
                    "Repository URL is invalid.", ex
            );
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || !"github.com".equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo() != null
                || uri.getPort() != -1
                || uri.getQuery() != null
                || uri.getFragment() != null) {
            throw new IllegalArgumentException(
                    "Only HTTPS URLs on github.com are allowed; " +
                            "credentials, ports, query strings and fragments are forbidden."
            );
        }

        // Use the raw path so encoded separators cannot be decoded silently.
        String path = getPath(uri);

        return path.split("/", -1);
    }

    private static @NonNull String getPath(URI uri) {
        String path = uri.getRawPath();

        if (path == null || !path.startsWith("/")) {
            throw new IllegalArgumentException("Repository URL must contain owner and repository.");
        }

        // Remove exactly one leading slash.
        path = path.substring(1);

        // Accept a single optional .git suffix.
        if (path.endsWith(".git")) {
            path = path.substring(0, path.length() - 4);
        }

        // Do not accept trailing slashes or empty path segments.
        if (path.isBlank() || path.endsWith("/")
                || path.contains("//") || path.contains("\\")) {
            throw new IllegalArgumentException(
                    "URL must identify exactly one GitHub repository."
            );
        }

        // Reject encoded characters rather than risk URL normalization tricks.
        if (path.contains("%")) {
            throw new IllegalArgumentException(
                    "Percent-encoded repository paths are not allowed."
            );
        }
        return path;
    }
}
