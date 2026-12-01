package dev.nosurprise.auth.client.dto;

import java.util.List;
import java.util.UUID;

/** Identity returned by the User internal API. */
public record IdentityDto(UUID id, String email, boolean emailVerified, String provider, boolean blocked,
                          List<String> roles) {
}
