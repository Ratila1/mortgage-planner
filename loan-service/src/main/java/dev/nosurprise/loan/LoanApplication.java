package dev.nosurprise.loan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Сервис микрозаймов: заявки, типы, скоринг, подпись, договоры, кредитная история, джобы.
 * <p>
 * Сканирование идёт от {@code dev.nosurprise}, а не от {@code dev.nosurprise.loan}: бин outbox
 * ({@code dev.nosurprise.common.outbox}) при выносе модуля остался в общем пакете, и без явного
 * расширения границ его компоненты, сущность и репозиторий не попадают в контекст.
 */
@SpringBootApplication(scanBasePackages = "dev.nosurprise")
@EntityScan("dev.nosurprise")
@EnableJpaRepositories("dev.nosurprise")
@EnableScheduling
public class LoanApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoanApplication.class, args);
    }
}
