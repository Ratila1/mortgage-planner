package dev.nosurprise.loan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Сервис микрозаймов: заявки, типы, скоринг, подпись, договоры, кредитная история, джобы. */
@SpringBootApplication
public class LoanApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoanApplication.class, args);
    }
}
