package dev.nosurprise.notification.service;

import dev.nosurprise.notification.domain.Notification;
import dev.nosurprise.notification.domain.MailTemplate;
import dev.nosurprise.notification.repository.MailTemplateRepository;
import dev.nosurprise.notification.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Сервис управления уведомлениями и email-шаблонами (§MICROLOANS.md: notification-service).
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private static final String TEMPLATE_CACHE_PREFIX = "mail:template:";
    private static final Duration TEMPLATE_TTL = Duration.ofHours(1);

    private final NotificationRepository notificationRepository;
    private final MailTemplateRepository mailTemplateRepository;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public NotificationService(NotificationRepository notificationRepository,
                               MailTemplateRepository mailTemplateRepository,
                               StringRedisTemplate redis,
                               ObjectMapper objectMapper) {
        this.notificationRepository = notificationRepository;
        this.mailTemplateRepository = mailTemplateRepository;
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    // ===== Notifications =====

    /** Создаёт уведомление (идемпотентно по eventId). */
    @Transactional
    public Notification createIfAbsent(Notification notification) {
        if (notificationRepository.existsByEventId(notification.getEventId())) {
            return notificationRepository.findByEventId(notification.getEventId()).orElseThrow();
        }
        try {
            return notificationRepository.save(notification);
        } catch (DataIntegrityViolationException ex) {
            return notificationRepository.findByEventId(notification.getEventId()).orElseThrow();
        }
    }

    /** Лента уведомлений пользователя с пагинацией. */
    public Page<Notification> getUserNotifications(UUID userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    /** Количество непрочитанных уведомлений. */
    public long countUnread(UUID userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    /** Помечает уведомление как прочитанное. */
    @Transactional
    public void markAsRead(UUID notificationId, UUID userId) {
        notificationRepository.findById(notificationId)
                .filter(n -> n.getUserId().equals(userId))
                .ifPresent(n -> {
                    n.setRead(true);
                    notificationRepository.save(n);
                });
    }

    // ===== Mail Templates =====

    /** Получает шаблон с кэшированием в Redis (хранится весь объект, а не только ID). */
    public Optional<MailTemplate> getTemplate(String code, String locale) {
        String key = TEMPLATE_CACHE_PREFIX + code + ":" + locale;
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            try {
                MailTemplate found = objectMapper.readValue(cached, MailTemplate.class);
                return Optional.of(found);
            } catch (Exception ex) {
                redis.delete(key);
            }
        }
        return mailTemplateRepository.findByCodeAndLocale(code, locale)
                .map(t -> {
                    try {
                        redis.opsForValue().set(key, objectMapper.writeValueAsString(t), TEMPLATE_TTL);
                    } catch (Exception ex) {
                        // не критично: кэш не записался, запрашиваем из БД в следующий раз
                    }
                    return t;
                });
    }

    /** Инвалидирует кэш шаблона. */
    public void invalidateTemplateCache(String code, String locale) {
        String key = TEMPLATE_CACHE_PREFIX + code + ":" + locale;
        redis.delete(key);
    }

    /** Сохраняет/обновляет шаблон и инвалидирует кэш. */
    @Transactional
    public MailTemplate saveTemplate(MailTemplate template) {
        MailTemplate saved = mailTemplateRepository.save(template);
        invalidateTemplateCache(saved.getCode(), saved.getLocale());
        return saved;
    }
}