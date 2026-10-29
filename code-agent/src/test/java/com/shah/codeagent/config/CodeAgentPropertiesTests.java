package com.shah.codeagent.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodeAgentPropertiesTests {

    @Test
    void storesExpectedDatabaseName() {
        CodeAgentProperties properties = new CodeAgentProperties("code_agent");
        assertThat(properties.expectedMongoDatabase()).isEqualTo("code_agent");
    }
}
