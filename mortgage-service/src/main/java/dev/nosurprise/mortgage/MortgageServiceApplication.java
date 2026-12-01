package dev.nosurprise.mortgage;

import dev.nosurprise.mortgage.calculator.MortgageCalculator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MortgageServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MortgageServiceApplication.class, args);
    }

    @Bean
    MortgageCalculator mortgageCalculator() {
        return new MortgageCalculator();
    }

    @Bean
    ObjectMapper objectMapper() {
        return new ObjectMapper();
    }
}