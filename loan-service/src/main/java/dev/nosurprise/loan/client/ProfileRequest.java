package dev.nosurprise.loan.client;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProfileRequest(
        @NotNull String lastName,
        @NotNull String firstName,
        String middleName,
        @NotNull String phone,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 2) BigDecimal monthlyIncome,
        LocalDate birthDate,
        String sex,
        String country,
        String city
) {

    public ProfileData toData() {
        return new ProfileData(lastName, firstName, middleName, phone, monthlyIncome, birthDate, sex, country, city);
    }
}
