package dev.nosurprise.profile.event;

import java.util.UUID;

/** In-process signal that the profile phone changed; used to drop SMS bindings and the OTP cooldown. */
public record PhoneChangedEvent(UUID userId, String oldPhone, String newPhone) {
}
