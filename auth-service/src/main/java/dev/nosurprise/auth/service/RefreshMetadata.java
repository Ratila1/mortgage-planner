package dev.nosurprise.auth.service;

import java.time.Instant;
import java.util.List;

/**
 * Snapshot stored with a refresh token: roles/emailVerified/provider are kept so /refresh never
 * calls the User service. A role change invalidates the user's refresh tokens.
 */
public record RefreshMetadata(Instant createdAt, String issuedIp, List<String> roles, boolean emailVerified,
                              String provider) {
}
