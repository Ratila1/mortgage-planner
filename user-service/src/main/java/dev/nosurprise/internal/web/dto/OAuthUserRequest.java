package dev.nosurprise.internal.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** POST /internal/v1/users/oauth: OAuth provisioning/linking. */
public record OAuthUserRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull dev.nosurprise.identity.Provider provider,
        @Size(max = 255) String providerId,
        boolean providerEmailVerified) {
}
