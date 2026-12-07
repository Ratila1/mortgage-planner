package dev.nosurprise.loan.client;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProfileData(String lastName, String firstName, String middleName, String phone,
                          BigDecimal monthlyIncome, LocalDate birthDate, String sex, String country, String city) {
}
