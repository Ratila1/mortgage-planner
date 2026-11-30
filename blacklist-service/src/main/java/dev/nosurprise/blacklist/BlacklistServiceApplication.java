package dev.nosurprise.blacklist;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Сервис чёрного списка: ведёт админ, проверяют другие сервисы (BLACKLIST.md). */
@SpringBootApplication
public class BlacklistServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(BlacklistServiceApplication.class, args);
    }
}
