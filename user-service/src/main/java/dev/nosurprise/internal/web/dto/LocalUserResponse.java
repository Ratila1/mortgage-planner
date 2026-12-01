package dev.nosurprise.internal.web.dto;

import dev.nosurprise.identity.IdentityView;

/** Response of POST /internal/v1/users/local: identity plus whether the account was created. */
public record LocalUserResponse(IdentityView identity, boolean created) {
}
