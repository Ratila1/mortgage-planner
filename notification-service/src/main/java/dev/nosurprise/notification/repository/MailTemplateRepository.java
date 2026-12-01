package dev.nosurprise.notification.repository;

import dev.nosurprise.notification.domain.MailTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Репозиторий шаблонов email. */
public interface MailTemplateRepository extends JpaRepository<MailTemplate, UUID> {

    Optional<MailTemplate> findByCodeAndLocale(String code, String locale);

    Optional<MailTemplate> findByCode(String code);
}