package com.shah.codeagent.patch.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PatchPipelineProperties.class)
public class PatchPipelineConfiguration {
}
