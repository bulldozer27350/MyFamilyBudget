package com.moe.myfamilybudget.infra.mail;

import com.moe.myfamilybudget.application.port.EmailMessage;
import com.moe.myfamilybudget.application.port.EmailSendException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Vérifie l'envoi SMTP réel via un serveur SMTP minimal local sans dépendre
 * de Gmail ni de Zimbra (MAIL-004).
 */
class SmtpEmailSenderIntegrationTest {

    @Test
    void sendsMessageOverRealSmtpConversation() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            CompletableFuture<String> transcriptFuture = CompletableFuture.supplyAsync(() -> {
                try (Socket socket = serverSocket.accept();
                     BufferedReader in = new BufferedReader(
                             new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter out = new BufferedWriter(
                             new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
                    StringBuilder transcript = new StringBuilder();
                    writeLine(out, "220 localhost ESMTP test");
                    boolean inData = false;
                    String line;
                    while ((line = in.readLine()) != null) {
                        transcript.append(line).append('\n');
                        if (inData) {
                            if (".".equals(line)) {
                                inData = false;
                                writeLine(out, "250 OK queued");
                            }
                        } else if (line.startsWith("EHLO") || line.startsWith("HELO")) {
                            writeLine(out, "250-localhost");
                            writeLine(out, "250 OK");
                        } else if (line.startsWith("MAIL FROM:")) {
                            writeLine(out, "250 OK");
                        } else if (line.startsWith("RCPT TO:")) {
                            writeLine(out, "250 OK");
                        } else if ("DATA".equals(line)) {
                            inData = true;
                            writeLine(out, "354 End data with <CR><LF>.<CR><LF>");
                        } else if ("QUIT".equals(line)) {
                            writeLine(out, "221 Bye");
                            break;
                        } else {
                            writeLine(out, "250 OK");
                        }
                    }
                    return transcript.toString();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });

            MailProperties properties = new MailProperties();
            properties.setEnabled(true);
            properties.setHost("127.0.0.1");
            properties.setPort(port);
            properties.setAuth(false);
            properties.setStarttls(false);
            properties.setSsl(false);
            properties.setFrom("no-reply@example.net");
            properties.setFromName("MyFamilyBudget");

            MailConfiguration config = new MailConfiguration();
            JavaMailSender sender = config.javaMailSender(properties);
            SmtpEmailSenderAdapter adapter = new SmtpEmailSenderAdapter(sender, properties);

            adapter.send(new EmailMessage(
                    "destinataire@example.net",
                    "Validation compte",
                    "Bonjour, validez votre adresse."));

            String transcript = transcriptFuture.get(10, TimeUnit.SECONDS);
            assertTrue(transcript.contains("MAIL FROM:<no-reply@example.net>"));
            assertTrue(transcript.contains("RCPT TO:<destinataire@example.net>"));
            assertTrue(transcript.contains("Bonjour, validez votre adresse."));
        }
    }

    @Test
    void rejectsSendWhenDisabled() {
        MailProperties properties = new MailProperties();
        properties.setEnabled(false);
        JavaMailSender sender = new MailConfiguration().javaMailSender(properties);
        SmtpEmailSenderAdapter adapter = new SmtpEmailSenderAdapter(sender, properties);

        assertThrows(EmailSendException.class, () -> adapter.send(new EmailMessage(
                "user@example.net", "Sujet", "Contenu")));
    }

    private static void writeLine(BufferedWriter out, String line) throws IOException {
        out.write(line);
        out.write("\r\n");
        out.flush();
    }
}
