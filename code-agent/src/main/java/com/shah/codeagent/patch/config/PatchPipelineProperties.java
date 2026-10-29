package com.shah.codeagent.patch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("code-agent.patch-pipeline")
public class PatchPipelineProperties {
    private String githubToken = "";
    private String sandboxImage = "maven:3.9-eclipse-temurin-21";
    private Duration sandboxTimeout = Duration.ofMinutes(5);
    private Duration gitTimeout = Duration.ofSeconds(30);
    private String baseUrl = "https://api.github.com";
    private int memoryMb = 1024;
    private int cpuCount = 2;
    private int pidsLimit = 128;
    private long maxPatchBytes = 500_000;
    private String branchPrefix = "codeagent/approved-";

    public String getGithubToken() {
        return githubToken;
    }

    public void setGithubToken(String v) {
        githubToken = v;
    }

    public String getSandboxImage() {
        return sandboxImage;
    }

    public void setSandboxImage(String v) {
        sandboxImage = v;
    }

    public Duration getSandboxTimeout() {
        return sandboxTimeout;
    }

    public void setSandboxTimeout(Duration v) {
        sandboxTimeout = v;
    }

    public Duration getGitTimeout() {
        return gitTimeout;
    }

    public void setGitTimeout(Duration v) {
        gitTimeout = v;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String v) {
        baseUrl = v;
    }

    public int getMemoryMb() {
        return memoryMb;
    }

    public void setMemoryMb(int v) {
        memoryMb = v;
    }

    public int getCpuCount() {
        return cpuCount;
    }

    public void setCpuCount(int v) {
        cpuCount = v;
    }

    public int getPidsLimit() {
        return pidsLimit;
    }

    public void setPidsLimit(int v) {
        pidsLimit = v;
    }

    public long getMaxPatchBytes() {
        return maxPatchBytes;
    }

    public void setMaxPatchBytes(long v) {
        maxPatchBytes = v;
    }

    public String getBranchPrefix() {
        return branchPrefix;
    }

    public void setBranchPrefix(String v) {
        branchPrefix = v;
    }
}
