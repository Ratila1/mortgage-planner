package dev.nosurprise.mortgage.config;

import dev.nosurprise.mortgage.domain.OfferDocument;
import dev.nosurprise.mortgage.repository.OfferRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Демо-офферы банков (§6.1). Повторяет сид монолита (V5__seed_offers.sql),
 * но в MongoDB и только если коллекция пуста — повторный запуск ничего не меняет.
 */
@Component
public class OfferSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OfferSeeder.class);

    private final OfferRepository repository;

    public OfferSeeder(OfferRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        List<OfferDocument> seed = List.of(
                new OfferDocument("11111111-1111-1111-1111-111111111111", "Aurora Bank",
                        new BigDecimal("9.50"), new BigDecimal("10.00"), 360, true),
                new OfferDocument("22222222-2222-2222-2222-222222222222", "Boreas Bank",
                        new BigDecimal("10.20"), new BigDecimal("15.00"), 300, true),
                new OfferDocument("33333333-3333-3333-3333-333333333333", "Cetus Bank",
                        new BigDecimal("8.90"), new BigDecimal("20.00"), 240, true),
                new OfferDocument("44444444-4444-4444-4444-444444444444", "Draco Bank",
                        new BigDecimal("11.00"), new BigDecimal("5.00"), 360, true)
        );
        repository.saveAll(seed);
        log.info("Seeded {} demo bank offers", seed.size());
    }
}
