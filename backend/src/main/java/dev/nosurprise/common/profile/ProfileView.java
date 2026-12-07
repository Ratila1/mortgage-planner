package dev.nosurprise.common.profile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Profile projection for other core modules and controllers (the entity never leaves the service). */
public record ProfileView(UUID userId, String lastName, String firstName, String middleName, String phone,
                          boolean phoneVerified, BigDecimal monthlyIncome, LocalDate birthDate, Sex sex,
                          String country, String city, Instant updatedAt, Long version) {
}
