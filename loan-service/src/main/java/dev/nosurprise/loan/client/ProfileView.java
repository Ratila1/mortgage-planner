package dev.nosurprise.loan.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ProfileView(UUID userId, String lastName, String firstName, String middleName,
                          String phone, boolean phoneVerified, BigDecimal monthlyIncome,
                          LocalDate birthDate, String sex, String country, String city) {
}
