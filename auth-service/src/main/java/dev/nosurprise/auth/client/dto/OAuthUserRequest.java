package dev.nosurprise.auth.client.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** OAuth provisioning/linking request sent to the User service. */
public record OAuthUserRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank String provider,
        @Size(max = 255) String providerId,
        boolean providerEmailVerified) {
}
