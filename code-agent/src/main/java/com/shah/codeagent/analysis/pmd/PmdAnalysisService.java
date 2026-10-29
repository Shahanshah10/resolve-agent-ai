package com.shah.codeagent.analysis.pmd;

import net.sourceforge.pmd.PMDConfiguration;
import net.sourceforge.pmd.PmdAnalysis;
import net.sourceforge.pmd.lang.LanguageRegistry;
import net.sourceforge.pmd.reporting.Report;
import net.sourceforge.pmd.reporting.RuleViolation;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

@Service
public class PmdAnalysisService {

    private static final int MAX_JAVA_FILES = 20_000;
    private static final long MAX_FILE_SIZE = 1_048_576L;

    private static final Set<String> EXCLUDED_DIRECTORIES = Set.of(
            ".git",
            "node_modules",
            "target",
            "build",
            "dist",
            ".gradle",
            "coverage"
    );

    private static final List<String> RULESETS = List.of(
            "category/java/bestpractices.xml",
            "category/java/errorprone.xml",
            "category/java/performance.xml",
            "category/java/design.xml"
    );

    public PmdAnalysisResult analyze(Path repositoryRoot)
            throws IOException {

        Path root = repositoryRoot.toAbsolutePath().normalize();

        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)
                || Files.isSymbolicLink(root)) {
            throw new IllegalArgumentException(
                    "Repository root must be an existing, non-symlink directory"
            );
        }

        List<Path> javaFiles = discoverJavaFiles(root);

        if (javaFiles.size() > MAX_JAVA_FILES) {
            throw new IllegalArgumentException(
                    "Repository exceeds the maximum of "
                            + MAX_JAVA_FILES + " Java files"
            );
        }

        if (javaFiles.isEmpty()) {
            return new PmdAnalysisResult(
                    "PMD",
                    0,
                    0,
                    List.of()
            );
        }

        PMDConfiguration configuration = new PMDConfiguration();

        configuration.setDefaultLanguageVersion(LanguageRegistry.CPD.getLanguageVersionById("java", "21"));

        RULESETS.forEach(configuration::addRuleSet);

        List<PmdFinding> findings = new ArrayList<>();

        try (PmdAnalysis pmd = PmdAnalysis.create(configuration)) {

            for (Path javaFile : javaFiles) {
                pmd.files().addFile(javaFile);
            }

            Report report = pmd.performAnalysisAndCollectReport();

            for (RuleViolation violation : report.getViolations()) {
                Path reportedFile = Path.of(
                        violation.getFileId().getAbsolutePath()).toAbsolutePath().normalize();

                String relativePath = root.relativize(reportedFile)
                        .toString()
                        .replace('\\', '/');

                findings.add(new PmdFinding(
                        "PMD",
                        violation.getRule().getName(),
                        violation.getDescription(),
                        relativePath,
                        violation.getBeginLine(),
                        violation.getBeginColumn(),
                        violation.getRule().getPriority().toString()
                ));
            }

            if (!report.getProcessingErrors().isEmpty()
                    || !report.getConfigurationErrors().isEmpty()) {
                throw new IllegalStateException(
                        "PMD encountered processing or configuration errors"
                );
            }
        }

        return new PmdAnalysisResult(
                "PMD",
                javaFiles.size(),
                findings.size(),
                findings
        );
    }

    private List<Path> discoverJavaFiles(Path root) throws IOException {
        List<Path> javaFiles = new ArrayList<>();

        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.toList()) {
                if (path.equals(root)) {
                    continue;
                }

                Path relative = root.relativize(path);

                boolean excluded = false;

                for (Path segment : relative) {
                    if (EXCLUDED_DIRECTORIES.contains(
                            segment.toString())) {
                        excluded = true;
                        break;
                    }
                }

                if (excluded || Files.isSymbolicLink(path)) {
                    continue;
                }

                if (Files.isRegularFile(
                        path, LinkOption.NOFOLLOW_LINKS)
                        && path.getFileName().toString().endsWith(".java")
                        && Files.size(path) <= MAX_FILE_SIZE) {
                    javaFiles.add(path);
                }

                if (javaFiles.size() > MAX_JAVA_FILES) {
                    break;
                }
            }
        }

        return List.copyOf(javaFiles);
    }
}