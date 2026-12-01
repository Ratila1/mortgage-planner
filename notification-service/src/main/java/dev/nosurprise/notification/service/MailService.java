package dev.nosurprise.notification.service;

import dev.nosurprise.common.event.MailRequested;
import dev.nosurprise.common.exception.ApplicationException;
import dev.nosurprise.notification.domain.MailTemplate;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Сервис отправки email через JavaMailSender (§MICROLOANS.md: notification-service).
 * Локально используется Mailpit (порт 1025/8025).
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(.+?)\\}\\}");

    private final JavaMailSender mailSender;
    private final NotificationService notificationService;
    private final String fromAddress;

    public MailService(JavaMailSender mailSender,
                       NotificationService notificationService,
                       @Value("${spring.mail.username:}") String fromAddress) {
        this.mailSender = mailSender;
        this.notificationService = notificationService;
        this.fromAddress = fromAddress;
    }

    /**
     * Отправляет письмо на основе события MailRequested.
     * Поддерживает подстановку плейсхолдеров {{key}} в subject/body из data события.
     */
    public void send(MailRequested event) {
        // MailRequested содержит готовый subject/body — просто отправляем
        sendSimple(event.to(), event.subject(), event.body());
    }

    /**
     * Отправляет письмо на основе шаблона.
     * Плейсхолдеры {{key}} заменяются на значения из data.
     */
    public void sendFromTemplate(String to, String templateCode, String locale,
                                 Map<String, String> data) {
        MailTemplate template = notificationService.getTemplate(templateCode, locale)
                .orElseThrow(() -> new MailTemplateNotFoundException(
                        "Mail template not found: code=" + templateCode + ", locale=" + locale));

        String subject = replacePlaceholders(template.getSubject(), data);
        String body = replacePlaceholders(template.getBodyTemplate(), data);

        sendSimple(to, subject, body);
    }

    private void sendSimple(String to, String subject, String body) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body, false); // plain text
            mailSender.send(message);
            log.info("Email sent to {}", to);
        } catch (MessagingException ex) {
            log.error("Failed to send email to {}: {}", to, ex.getMessage(), ex);
            throw new MailSendException("Failed to send email to " + to, ex);
        }
    }

    private static String replacePlaceholders(String text, Map<String, String> data) {
        if (text == null || data == null || data.isEmpty()) {
            return text;
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String replacement = data.getOrDefault(key, "");
            if (replacement == null) {
                replacement = "";
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}

/** Исключение при ошибке отправки email. */
public class MailSendException extends ApplicationException {
    public MailSendException(String message, Throwable cause) {
        super(message, cause);
    }
}

/** Исключение когда шаблон письма не найден. */
public class MailTemplateNotFoundException extends ApplicationException {
    public MailTemplateNotFoundException(String message) {
        super(message);
    }
}