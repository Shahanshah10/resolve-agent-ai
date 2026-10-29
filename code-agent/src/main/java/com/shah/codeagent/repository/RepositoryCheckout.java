package com.shah.codeagent.repository;

import java.io.IOException;
import java.nio.file.Path;

public record RepositoryCheckout(Path directory, String revision, String branch) implements AutoCloseable {
    private final static int MAX_RECURSION_DEPTH = 64;

    public RepositoryCheckout {
        if (directory == null || revision == null || branch == null) {
            throw new IllegalArgumentException("Checkout fields are required.");
        }
    }

    @Override
    public void close() throws IOException {
        RepositoryCheckoutCleaner.delete(directory, MAX_RECURSION_DEPTH);
    }
}
