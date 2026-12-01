package dev.nosurprise.internal.web;

import dev.nosurprise.loan.signing.SigningService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Internal API consumed by sms-verification-service; protected by X-Service-Token.
 * The phone lookup moved to the User service (GET /internal/v1/users/by-phone).
 */
@RestController
@RequestMapping("/api/internal")
public class InternalController {

    private final SigningService signing;

    public InternalController(SigningService signing) {
        this.signing = signing;
    }

    @PostMapping("/verifications/{id}/complete")
    public ResponseEntity<Void> completeVerification(@PathVariable UUID id) {
        signing.completeTelegramVerification(id);
        return ResponseEntity.ok().build();
    }
}
