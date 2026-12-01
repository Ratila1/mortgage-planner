package dev.nosurprise.notification.service;

import dev.nosurprise.notification.domain.MailTemplate;
import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.repository.MailTemplateRepository;
import dev.nosurprise.notification.repository.NotificationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-тест NotificationService с моками репозиториев.
 * Redis мокируется только в тестах, где он используется (шаблоны).
 */
@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    NotificationRepository notificationRepository;

    @Mock
    MailTemplateRepository mailTemplateRepository;

    @Mock
    StringRedisTemplate redis;

    @Mock
    ObjectMapper objectMapper;

    @Test
    @DisplayName("создаёт уведомление если eventId не существует (идемпотентность)")
    void createIfAbsentNew() {
        NotificationService service = new NotificationService(notificationRepository, mailTemplateRepository, redis,
                objectMapper);

        UUID userId = UUID.randomUUID();
        String eventId = UUID.randomUUID().toString();
        Notification notification = new Notification(userId, eventId, "test", "Title", "Body", "/link");

        when(notificationRepository.existsByEventId(eventId)).thenReturn(false);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        Notification saved = service.createIfAbsent(notification);

        assertThat(saved.getEventId()).isEqualTo(eventId);
        verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    @DisplayName("возвращает существующее уведомление при повторном eventId (идемпотентность)")
    void createIfAbsentDuplicate() {
        NotificationService service = new NotificationService(notificationRepository, mailTemplateRepository, redis,
                objectMapper);

        UUID userId = UUID.randomUUID();
        String eventId = UUID.randomUUID().toString();
        Notification existing = new Notification(userId, eventId, "test", "Title", "Body", "/link");
        existing.setRead(true);

        when(notificationRepository.existsByEventId(eventId)).thenReturn(true);
        when(notificationRepository.findByEventId(eventId)).thenReturn(Optional.of(existing));

        Notification saved = service.createIfAbsent(new Notification(userId, eventId, "test", "NewTitle", "NewBody", "/new"));

        assertThat(saved).isEqualTo(existing);
        verify(notificationRepository).findByEventId(eventId);
    }

    @Test
    @DisplayName("возвращает страницу уведомлений пользователя")
    void getUserNotifications() {
        NotificationService service = new NotificationService(notificationRepository, mailTemplateRepository, redis,
                objectMapper);

        UUID userId = UUID.randomUUID();
        Notification n1 = new Notification(userId, "evt-1", "t", "Title1", "Body1", "/1");
        Notification n2 = new Notification(userId, "evt-2", "t", "Title2", "Body2", "/2");
        Page<Notification> page = new PageImpl<>(List.of(n1, n2));

        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(eq(userId), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(page);

        Page<Notification> result = service.getUserNotifications(userId, org.springframework.data.domain.PageRequest.of(0, 20));

        assertThat(result.getContent()).hasSize(2).containsExactly(n1, n2);
    }

    @Test
    @DisplayName("возвращает количество непрочитанных")
    void countUnread() {
        NotificationService service = new NotificationService(notificationRepository, mailTemplateRepository, redis,
                objectMapper);

        UUID userId = UUID.randomUUID();
        when(notificationRepository.countByUserIdAndReadFalse(userId)).thenReturn(5L);

        long count = service.countUnread(userId);

        assertThat(count).isEqualTo(5L);
    }

    @Test
    @DisplayName("помечает уведомление как прочитанное")
    void markAsRead() {
        NotificationService service = new NotificationService(notificationRepository, mailTemplateRepository, redis,
                objectMapper);

        UUID userId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Notification notification = new Notification(userId, "evt-1", "t", "Title", "Body", "/link");

        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        service.markAsRead(notificationId, userId);

        assertThat(notification.isRead()).isTrue();
        verify(notificationRepository).save(notification);
    }

    @Test
    @DisplayName("не помечает чужое уведомление")
    void markAsReadOtherUser() {
        NotificationService service = new NotificationService(notificationRepository, mailTemplateRepository, redis,
                objectMapper);

        UUID userId = UUID.randomUUID();
        UUID otherUser = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Notification notification = new Notification(otherUser, "evt-1", "t", "Title", "Body", "/link");

        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

        service.markAsRead(notificationId, userId);

        assertThat(notification.isRead()).isFalse();
        verify(notificationRepository, never()).save(any());
    }
}