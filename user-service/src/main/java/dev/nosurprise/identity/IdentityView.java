package dev.nosurprise.identity;

import dev.nosurprise.identity.UserEntity;

import java.util.List;
import java.util.UUID;

/** Identity projection returned by the internal API and used to issue access tokens. */
public record IdentityView(UUID id, String email, boolean emailVerified, String provider, boolean blocked,
                           List<String> roles) {

    public static IdentityView from(UserEntity user) {
        return new IdentityView(user.getId(), user.getEmail(), user.isEmailVerified(),
                user.getProvider() == null ? null : user.getProvider().name(), user.isBlocked(),
                user.getRoles().stream().map(Enum::name).sorted().toList());
    }
}
