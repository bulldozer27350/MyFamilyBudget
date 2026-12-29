package com.moe.myfamilybudget.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void allowsSingleUserWithH2AndKeepsConsoleSettingUnchanged() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.PROPERTY_NAME, "SINGLE_USER")
                .withProperty("spring.datasource.url", "jdbc:h2:mem:testdb")
                .withProperty("spring.h2.console.enabled", "true");

        assertDoesNotThrow(() -> new DeploymentModeEnvironmentPostProcessor().postProcessEnvironment(env, null));
        assertTrue(env.getProperty("spring.h2.console.enabled", Boolean.class, false));
    }

    @Test
    void allowsSingleUserWithPostgres() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.PROPERTY_NAME, "SINGLE_USER")
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/mfb")
                .withProperty("spring.datasource.driver-class-name", "org.postgresql.Driver");

        assertDoesNotThrow(() -> new DeploymentModeEnvironmentPostProcessor().postProcessEnvironment(env, null));
    }

    @Test
    void allowsMultiUserWithPostgresAndDisablesH2Console() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.PROPERTY_NAME, "MULTI_USER")
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/mfb")
                .withProperty("spring.datasource.driver-class-name", "org.postgresql.Driver")
                .withProperty("spring.h2.console.enabled", "true");

        assertDoesNotThrow(() -> new DeploymentModeEnvironmentPostProcessor().postProcessEnvironment(env, null));
        assertFalse(env.getProperty("spring.h2.console.enabled", Boolean.class, true));
    }

    @Test
    void rejectsMultiUserWithH2OutsideTestProfile() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.PROPERTY_NAME, "MULTI_USER")
                .withProperty("spring.datasource.url", "jdbc:h2:file:./data/myfamilybudget")
                .withProperty("spring.h2.console.enabled", "true");

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new DeploymentModeEnvironmentPostProcessor().postProcessEnvironment(env, null));
        assertTrue(ex.getMessage().contains("PostgreSQL"));
        assertFalse(env.getProperty("spring.h2.console.enabled", Boolean.class, true));
    }

    @Test
    void allowsMultiUserWithH2InTestProfileAndDisablesH2Console() {
        MockEnvironment env = new MockEnvironment()
                .withProperty(DeploymentMode.PROPERTY_NAME, "MULTI_USER")
                .withProperty("spring.datasource.url", "jdbc:h2:mem:testdb")
                .withProperty("spring.h2.console.enabled", "true");
        env.setActiveProfiles("test");

        assertDoesNotThrow(() -> new DeploymentModeEnvironmentPostProcessor().postProcessEnvironment(env, null));
        assertFalse(env.getProperty("spring.h2.console.enabled", Boolean.class, true));
    }
}
