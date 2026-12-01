package dev.nosurprise.userclient.dto;

import dev.nosurprise.common.profile.ProfileView;
import dev.nosurprise.common.profile.Sex;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Wire format of the User profile API (money is a string, as everywhere in the public contract). */
public record ProfileDto(String lastName, String firstName, String middleName, String phone, boolean phoneVerified,
                         String monthlyIncome, LocalDate birthDate, String sex, String country, String city,
                         Long version) {

    public ProfileView toView(UUID userId) {
        return new ProfileView(userId, lastName, firstName, middleName, phone, phoneVerified,
                monthlyIncome == null ? null : new BigDecimal(monthlyIncome), birthDate,
                sex == null ? null : Sex.valueOf(sex), country, city, null, version);
    }
}
