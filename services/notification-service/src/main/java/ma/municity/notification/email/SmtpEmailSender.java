package ma.municity.notification.email;

import jakarta.enterprise.context.ApplicationScoped;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Client SMTP UTF-8 minimal pour MailHog (RFC 5321).
 * Protège contre l'injection d'en-têtes (CRLF) et applique un timeout borné.
 */
@ApplicationScoped
public class SmtpEmailSender implements EmailSender {

    private final String host;
    private final int port;
    private final String from;
    private final int timeoutMs;

    public SmtpEmailSender() {
        this(
                envOrDefault("SMTP_HOST", "mailhog"),
                parseIntEnv("SMTP_PORT", 1025),
                envOrDefault("SMTP_FROM", "noreply@municity.local"),
                parseIntEnv("SMTP_TIMEOUT_MS", 5000)
        );
    }

    public SmtpEmailSender(String host, int port, String from, int timeoutMs) {
        this.host = host;
        this.port = port;
        this.from = sanitizeHeader(from);
        this.timeoutMs = timeoutMs;
    }

    @Override
    public void send(EmailMessage message) {
        String recipient = sanitizeHeader(message.to());
        String correlationId = sanitizeHeader(message.correlationId());
        String encodedSubject = "=?UTF-8?B?"
                + Base64.getEncoder().encodeToString(message.subject().getBytes(StandardCharsets.UTF_8))
                + "?=";

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            socket.setSoTimeout(timeoutMs);

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

            expectCode(reader, 220, "SMTP_GREETING");
            sendCommand(writer, reader, "EHLO municity-notification", 250, "SMTP_EHLO");
            sendCommand(writer, reader, "MAIL FROM:<" + from + ">", 250, "SMTP_MAIL_FROM");
            sendCommand(writer, reader, "RCPT TO:<" + recipient + ">", 250, "SMTP_RCPT_TO");
            sendCommand(writer, reader, "DATA", 354, "SMTP_DATA");

            writer.write("From: MuniCity <" + from + ">\r\n");
            writer.write("To: <" + recipient + ">\r\n");
            writer.write("Subject: " + encodedSubject + "\r\n");
            writer.write("X-Correlation-ID: " + correlationId + "\r\n");
            writer.write("MIME-Version: 1.0\r\n");
            writer.write("Content-Type: text/plain; charset=UTF-8\r\n");
            writer.write("Content-Transfer-Encoding: 8bit\r\n");
            writer.write("\r\n");
            for (String line : message.body().replace("\r\n", "\n").split("\n", -1)) {
                writer.write(line.startsWith(".") ? "." + line : line);
                writer.write("\r\n");
            }
            writer.write(".\r\n");
            writer.flush();

            expectCode(reader, 250, "SMTP_ACCEPT");
            writer.write("QUIT\r\n");
            writer.flush();
        } catch (EmailDeliveryException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new EmailDeliveryException("SMTP_IO_ERROR",
                    "Échec de connexion SMTP (" + ex.getClass().getSimpleName() + ")", ex);
        }
    }

    private static void sendCommand(BufferedWriter writer, BufferedReader reader,
                                    String command, int expectedCode, String errorCode) throws IOException {
        writer.write(command + "\r\n");
        writer.flush();
        expectCode(reader, expectedCode, errorCode);
    }

    private static void expectCode(BufferedReader reader, int expectedCode, String errorCode) throws IOException {
        String lastLine = null;
        while (true) {
            String line = reader.readLine();
            if (line == null) {
                throw new EmailDeliveryException(errorCode, "Connexion SMTP fermée prématurément");
            }
            lastLine = line;
            if (line.length() < 4 || line.charAt(3) != '-') {
                break;
            }
        }
        String prefix = String.valueOf(expectedCode);
        if (!lastLine.startsWith(prefix)) {
            throw new EmailDeliveryException(errorCode, "Réponse SMTP inattendue: " + sanitizeHeader(lastLine));
        }
    }

    private static String sanitizeHeader(String value) {
        if (value == null) return "";
        return value.replaceAll("[\\r\\n]", "").trim();
    }

    private static String envOrDefault(String key, String fallback) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? fallback : v.trim();
    }

    private static int parseIntEnv(String key, int fallback) {
        String v = System.getenv(key);
        if (v == null || v.isBlank()) return fallback;
        return Integer.parseInt(v.trim());
    }
}

