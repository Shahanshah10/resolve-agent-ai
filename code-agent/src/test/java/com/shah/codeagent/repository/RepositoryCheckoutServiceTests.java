package com.shah.codeagent.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.shah.codeagent.repository.domain.RepositoryRegistration;

class RepositoryCheckoutServiceTests {
    @TempDir
    Path temp;

    @Test
    void clonesRepositoryAndChecksOutRequestedRevision() throws Exception {
        Path source = temp.resolve("source");
        Files.createDirectories(source);
        Files.writeString(source.resolve("App.java"), "class App {}\n", StandardCharsets.UTF_8);
        String revision;
        try (Git git = Git.init().setDirectory(source.toFile()).call()) {
            git.add().addFilepattern("App.java").call();
            revision = git.commit().setMessage("initial")
                    .setAuthor("Test", "test@example.com")
                    .setCommitter("Test", "test@example.com").call().getId().getName();
        }
        RepositoryRegistration repository = mock(RepositoryRegistration.class);
        when(repository.isActive()).thenReturn(true);
        when(repository.getCanonicalUrl()).thenReturn(source.toUri().toString());
        when(repository.getDefaultBranch()).thenReturn("master");

        try (RepositoryCheckout checkout = new RepositoryCheckoutService("").checkout(repository, revision)) {
            assertEquals(revision, checkout.revision());
            assertEquals("master", checkout.branch());
            assertEquals("class App {}\n", Files.readString(checkout.directory().resolve("App.java")));
            assertTrue(Files.isDirectory(checkout.directory()));
        }
    }
}
