package com.moe.myfamilybudget.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeploymentModeEnvironmentPostProcessorTest {

    @Test
    void acceptsSingleUserFromProperty() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.PROPERTY_NAME, "SINGLE_USER");

        assertEquals(DeploymentMode.SINGLE_USER, DeploymentModeEnvironmentPostProcessor.validate(env));
    }

    @Test
    void acceptsMultiUserFromEnvVarName() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.ENV_VAR_NAME, "MULTI_USER");

        assertEquals(DeploymentMode.MULTI_USER, DeploymentModeEnvironmentPostProcessor.validate(env));
    }

    @Test
    void rejectsMissingMode() {
        MockEnvironment env = new MockEnvironment();

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> DeploymentModeEnvironmentPostProcessor.validate(env));
        assertTrue(ex.getMessage().contains(DeploymentMode.ENV_VAR_NAME));
    }

    @Test
    void rejectsBlankMode() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.PROPERTY_NAME, "   ");

        assertThrows(
                IllegalStateException.class,
                () -> DeploymentModeEnvironmentPostProcessor.validate(env));
    }

    @Test
    void rejectsUnknownOrLowercaseMode() {
        for (String invalid : new String[]{"single_user", "multi_user", "DEV", "STANDALONE"}) {
            MockEnvironment env = new MockEnvironment()
                    .withProperty(DeploymentMode.PROPERTY_NAME, invalid);

            IllegalStateException ex = assertThrows(
                    IllegalStateException.class,
                    () -> DeploymentModeEnvironmentPostProcessor.validate(env));
            assertTrue(ex.getMessage().contains(invalid));
        }
    }
}
