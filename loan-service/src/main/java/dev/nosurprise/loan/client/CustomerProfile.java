package dev.nosurprise.loan.client;

public record CustomerProfile(String lastName, String firstName, String middleName, String phone,
                              java.math.BigDecimal monthlyIncome, java.time.LocalDate birthDate,
                              String sex, String country, String city, boolean phoneVerified) {
}
