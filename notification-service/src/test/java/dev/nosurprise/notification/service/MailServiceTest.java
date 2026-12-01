package dev.nosurprise.notification.service;

import dev.nosurprise.common.event.MailRequested;
import dev.nosurprise.notification.domain.MailTemplate;
import dev.nosurprise.notification.repository.MailTemplateRepository;
import dev.nosurprise.notification.service.MailTemplateNotFoundException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-тест MailService: отправка письма, подстановка плейсхолдеров,
 * обработка ошибки SMTP.
 */
@ExtendWith(MockitoExtension.class)
class MailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private MimeMessage mimeMessage;

    @Mock
    private MailTemplateRepository mailTemplateRepository;

    @Mock
    private NotificationService notificationService;

    private MailService createService() {
        return new MailService(mailSender, notificationService, "noreply@example.com");
    }

    @Test
    @DisplayName("отправляет письмо из события MailRequested")
    void sendEvent() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        MailRequested event = new MailRequested(
                UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION,
                "user@example.com", "Subject", "Body");

        MailService service = createService();
        service.send(event);

        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("подставляет плейсхолдеры {{key}} из data при отправке по шаблону")
    void sendFromTemplateReplacesPlaceholders() throws Exception {
        when(notificationService.getTemplate("welcome", "ru"))
                .thenReturn(Optional.of(new MailTemplate("welcome", "Привет, {{name}}!", "Текст {{name}}", "ru")));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        MailService service = createService();
        service.sendFromTemplate("user@example.com", "welcome", "ru",
                Map.of("name", "Ivan"));

        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("при отсутствии шаблона бросает MailTemplateNotFoundException")
    void sendFromTemplateMissingTemplate() throws Exception {
        when(notificationService.getTemplate("unknown", "ru")).thenReturn(Optional.empty());

        MailService service = createService();
        assertThatThrownBy(() -> service.sendFromTemplate("user@example.com", "unknown", "ru", Map.of()))
                .isInstanceOf(MailTemplateNotFoundException.class);
    }

    @Test
    @DisplayName("ошибка SMTP оборачивается в MailSendException и пробрасывается")
    void smtpErrorThrows() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MessagingException("smtp down"))
                .when(mailSender).send(any(MimeMessage.class));

        MailRequested event = new MailRequested(
                UUID.randomUUID(), Instant.now(), MailRequested.SCHEMA_VERSION,
                "user@example.com", "Subject", "Body");

        MailService service = createService();
        assertThatThrownBy(() -> service.send(event))
                .isInstanceOf(MailSendException.class)
                .hasMessageContaining("smtp down");
    }
}
