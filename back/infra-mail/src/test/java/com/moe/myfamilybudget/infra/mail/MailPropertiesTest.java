package com.moe.myfamilybudget.infra.mail;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MailPropertiesTest {

    @Test
    void allowsDisabledMailInSingleUser() {
        MailProperties props = new MailProperties();
        props.setEnabled(false);

        assertDoesNotThrow(() -> props.validate(false));
        assertFalse(props.isConfigured());
    }

    @Test
    void rejectsDisabledMailInMultiUser() {
        MailProperties props = new MailProperties();
        props.setEnabled(false);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> props.validate(true));
        assertTrue(ex.getMessage().contains("MYFAMILYBUDGET_MAIL_ENABLED"));
    }

    @Test
    void rejectsSslAndStarttlsTogether() {
        MailProperties props = validProperties();
        props.setSsl(true);
        props.setStarttls(true);

        assertThrows(IllegalStateException.class, () -> props.validate(true));
        assertFalse(props.isConfigured());
    }

    @Test
    void rejectsMissingHostOrFromOrUsername() {
        MailProperties noHost = validProperties();
        noHost.setHost(" ");
        assertThrows(IllegalStateException.class, () -> noHost.validate(true));

        MailProperties noFrom = validProperties();
        noFrom.setFrom("");
        assertThrows(IllegalStateException.class, () -> noFrom.validate(true));

        MailProperties noUser = validProperties();
        noUser.setUsername(null);
        assertThrows(IllegalStateException.class, () -> noUser.validate(true));
    }

    @Test
    void neverExposesPasswordInToString() {
        MailProperties props = validProperties();
        props.setPassword("SUPER-SECRET-SMTP-PWD");

        assertFalse(props.toString().contains("SUPER-SECRET-SMTP-PWD"));
        assertTrue(props.toString().contains("***"));
    }

    @Test
    void acceptsValidConfiguration() {
        MailProperties props = validProperties();

        assertDoesNotThrow(() -> props.validate(true));
        assertTrue(props.isConfigured());
    }

    private static MailProperties validProperties() {
        MailProperties props = new MailProperties();
        props.setEnabled(true);
        props.setHost("smtp.example.net");
        props.setPort(587);
        props.setUsername("mailer");
        props.setPassword("secret");
        props.setAuth(true);
        props.setStarttls(true);
        props.setSsl(false);
        props.setFrom("no-reply@example.net");
        return props;
    }
}
