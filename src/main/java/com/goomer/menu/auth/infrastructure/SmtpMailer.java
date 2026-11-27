package com.goomer.menu.auth.infrastructure;

import com.goomer.menu.auth.application.AuthPorts.Mailer;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Envia por SMTP (no compose, o Mailpit). Falha de SMTP vai para o log e não interrompe o 202. */
public final class SmtpMailer implements Mailer {
  private static final Logger LOG = LoggerFactory.getLogger(SmtpMailer.class);

  private final JavaMailSender sender;
  private final String from;

  public SmtpMailer(JavaMailSender sender, String from) {
    this.sender = sender;
    this.from = from;
  }

  @Override
  public void sendPasswordReset(String toEmail, String toName, String resetLink) {
    try {
      MimeMessage message = sender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
      helper.setFrom(from);
      helper.setTo(new InternetAddress(toEmail, toName, StandardCharsets.UTF_8.name()));
      helper.setSubject("Redefinição de senha - Goomer Menu");
      helper.setText(
          "Olá, "
              + toName
              + ".\n\nPara criar uma nova senha, use o link abaixo (vale 30 minutos e uma única"
              + " vez):\n\n"
              + resetLink
              + "\n\nSe você não pediu a redefinição, ignore este e-mail.\n");
      sender.send(message);
    } catch (MailException | MessagingException | UnsupportedEncodingException error) {
      LOG.error(
          "[mailer] falha ao enviar redefinição de senha para {}: {}", toEmail, error.getMessage());
    }
  }
}
