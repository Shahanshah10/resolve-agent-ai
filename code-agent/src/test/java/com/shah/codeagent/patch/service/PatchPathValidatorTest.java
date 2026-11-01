package com.shah.codeagent.patch.service;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class PatchPathValidatorTest {
    private final PatchPathValidator validator = new PatchPathValidator();
    @Test void acceptsOrdinaryTextPatch() {
        String patch = "diff --git a/src/main/App.java b/src/main/App.java\nindex 1111111..2222222 100644\n--- a/src/main/App.java\n+++ b/src/main/App.java\n@@ -1 +1 @@\n-old\n+new\n";
        assertEquals(Set.of("src/main/App.java"), validator.validate(patch));
    }
    @Test void rejectsHunkWithMissingLinesBeforeGitApply() {
        String patch = "diff --git a/src/main/App.java b/src/main/App.java\n"
                + "--- a/src/main/App.java\n"
                + "+++ b/src/main/App.java\n"
                + "@@ -1,2 +1,2 @@\n"
                + "-old\n"
                + "+new\n";

        PatchPathValidator.UnsafePatchException error = assertThrows(
                PatchPathValidator.UnsafePatchException.class,
                () -> validator.validate(patch));

        assertEquals("Patch contains a malformed unified diff hunk.", error.getMessage());
    }
    @Test void rejectsTraversal() {
        String patch = "diff --git a/../../etc/passwd b/../../etc/passwd\n--- a/../../etc/passwd\n+++ b/../../etc/passwd\n";
        assertThrows(PatchPathValidator.UnsafePatchException.class, () -> validator.validate(patch));
    }
    @Test void rejectsAbsoluteAndWindowsPaths() {
        assertThrows(PatchPathValidator.UnsafePatchException.class, () -> validator.validate("diff --git a//etc/passwd b//etc/passwd\n"));
        assertThrows(PatchPathValidator.UnsafePatchException.class, () -> validator.validate("diff --git a/src\\evil.java b/src\\evil.java\n"));
    }
    @Test void rejectsWorkflowChanges() {
        assertThrows(PatchPathValidator.UnsafePatchException.class, () -> validator.validate("diff --git a/.github/workflows/ci.yml b/.github/workflows/ci.yml\n"));
    }
    @Test void rejectsSymlinkAndBinaryPatches() {
        assertThrows(PatchPathValidator.UnsafePatchException.class, () -> validator.validate("diff --git a/link b/link\nnew mode 120000\n"));
        assertThrows(PatchPathValidator.UnsafePatchException.class, () -> validator.validate("diff --git a/a b/a\nGIT binary patch\n"));
    }
}
