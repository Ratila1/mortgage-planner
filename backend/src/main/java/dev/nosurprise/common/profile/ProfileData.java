package dev.nosurprise.common.profile;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Profile form data: name, phone, monthly income in BYN and scoring fields. */
public record ProfileData(String lastName, String firstName, String middleName, String phone,
                          BigDecimal monthlyIncome, LocalDate birthDate, Sex sex, String country, String city) {
}
