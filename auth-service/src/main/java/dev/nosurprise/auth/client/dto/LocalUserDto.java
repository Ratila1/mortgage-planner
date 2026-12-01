package dev.nosurprise.auth.client.dto;

/** Response of POST /internal/v1/users/local: identity plus whether the account was created now. */
public record LocalUserDto(IdentityDto identity, boolean created) {
}
