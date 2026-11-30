package dev.nosurprise.policy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Сервис кредитной политики: скоринг заявок и правила (CREDIT_POLICY.md); чёрный список — в blacklist-service. */
@SpringBootApplication
public class CreditPolicyApplication {

    public static void main(String[] args) {
        SpringApplication.run(CreditPolicyApplication.class, args);
    }
}
