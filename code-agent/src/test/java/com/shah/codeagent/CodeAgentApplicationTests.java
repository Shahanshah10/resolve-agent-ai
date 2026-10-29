package com.shah.codeagent;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

class CodeAgentApplicationTests {
    @Test void applicationEnablesSpringBootAndDurableJobScheduling() {
        assertTrue(CodeAgentApplication.class.isAnnotationPresent(SpringBootApplication.class));
        assertTrue(CodeAgentApplication.class.isAnnotationPresent(EnableScheduling.class));
    }
}
