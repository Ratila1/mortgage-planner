package dev.nosurprise.loan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/** Сервис микрозаймов: заявки, типы, скоринг, подпись, договоры, кредитная история, джобы. */
@SpringBootApplication
@ComponentScan(basePackages = {"dev.nosurprise.loan", "dev.nosurprise.common.outbox"})
public class LoanApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoanApplication.class, args);
    }
}
