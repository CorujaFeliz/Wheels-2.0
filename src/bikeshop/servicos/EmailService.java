package bikeshop.servicos;

import jakarta.mail.Session;
import jakarta.mail.Authenticator;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.util.Properties;

/**
 * Serviço de envio de e-mail via SMTP usando Jakarta Mail.
 * Carrega configurações de ambiente e encapsula lógica de envio de token.
 */
public class EmailService {
    private final Session session;
    private final String from;

    public EmailService() {
        String host = "smtp.gmail.com";
        String port = "587";
        String user = System.getenv("SMTP_USER");
        String pass = System.getenv("SMTP_PASSWORD");
        from = user == null ? null : user.strip();
        if (from == null || from.isBlank() || pass == null || pass.isBlank()) {
            session = null;
            return;
        }
        String appPassword = pass.replaceAll("\\s+", "");

        Properties props = new Properties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.ssl.checkserveridentity", "true");
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", port);

        this.session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(from, appPassword);
            }
        });
    }
    /**
     * Envia o token de confirmação ao email do usuário.
     * Se falhar, apenas registra o erro internamente.
     *
     * @param recipientEmail destinatário
     * @param token          token de confirmação
     */
    public boolean sendTokenMail(String recipientEmail, String token) {
        return sendTokenMail(recipientEmail, token, 15);
    }

    public boolean sendTokenMail(String recipientEmail, String token, int minutes) {
        if (session == null) {
            System.err.println("Configure SMTP_USER e SMTP_PASSWORD no ambiente para enviar e-mails.");
            return false;
        }
        try {
            MimeMessage msg = new MimeMessage(session);
            msg.setFrom(new InternetAddress(from));
            msg.setRecipients(
                    Message.RecipientType.TO,
                    InternetAddress.parse(recipientEmail, false)
            );
            msg.setSubject("Wheels - Seu código", "UTF-8");
            String body = String.format(
                    "Olá!\n\n" +
                            "Use este código no Wheels (válido por %d minutos):\n\n" +
                            "%s\n\n" +
                            "Se não foi você, ignore este email.",
                    minutes, token
            );
            msg.setText(body, "UTF-8");
            Transport.send(msg);
            return true;
        } catch (MessagingException e) {
            System.err.println("Falha ao enviar email: " + e.getMessage());
            return false;
        }
    }
}
