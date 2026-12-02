package dev.nosurprise.internal.web;

import dev.nosurprise.identity.AccountNotFoundException;
import dev.nosurprise.identity.IdentityView;
import dev.nosurprise.identity.Provider;
import dev.nosurprise.identity.UserEntity;
import dev.nosurprise.identity.UserService;
import dev.nosurprise.internal.web.dto.CredentialsRequest;
import dev.nosurprise.internal.web.dto.EmailResponse;
import dev.nosurprise.internal.web.dto.EmailView;
import dev.nosurprise.internal.web.dto.KycLatestResponse;
import dev.nosurprise.internal.web.dto.LocalUserRequest;
import dev.nosurprise.internal.web.dto.LocalUserResponse;
import dev.nosurprise.internal.web.dto.OAuthUserRequest;
import dev.nosurprise.internal.web.dto.PurgeKycRequest;
import dev.nosurprise.internal.web.dto.StatusResponse;
import dev.nosurprise.internal.web.dto.UserByPhoneResponse;
import dev.nosurprise.kyc.KycDocumentContent;
import dev.nosurprise.kyc.KycMetadata;
import dev.nosurprise.kyc.KycService;
import dev.nosurprise.profile.ProfileData;
import dev.nosurprise.profile.ProfileNotFoundException;
import dev.nosurprise.profile.ProfileService;
import dev.nosurprise.profile.web.dto.ProfileResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Internal API consumed by Auth and loan (and SMS for the phone lookup). Protected by
 * X-Service-Token; passwords and password hashes cross this boundary but are never returned.
 * The contract changes additively only: consumers (loan/auth/sms) are deployed after the provider.
 */
@RestController
@RequestMapping("/internal/v1")
public class InternalController {

    private final UserService userService;
    private final ProfileService profileService;
    private final KycService kycService;

    public InternalController(UserService userService, ProfileService profileService, KycService kycService) {
        this.userService = userService;
        this.profileService = profileService;
        this.kycService = kycService;
    }

    @PostMapping("/users/local")
    LocalUserResponse createLocal(@Valid @RequestBody LocalUserRequest request) {
        UserService.LocalUser result = userService.createLocalUser(request.email(), request.password());
        return new LocalUserResponse(IdentityView.from(result.user()), result.created());
    }

    @PostMapping("/credentials/verify")
    IdentityView verifyCredentials(@Valid @RequestBody CredentialsRequest request) {
        return IdentityView.from(userService.verifyCredentials(request.email(), request.password()));
    }

    @PostMapping("/users/oauth")
    IdentityView provisionOAuth(@Valid @RequestBody OAuthUserRequest request) {
        UserEntity user = userService.provisionOAuthUser(request.email(), request.provider(),
                request.providerId(), request.providerEmailVerified());
        return IdentityView.from(user);
    }

    @GetMapping("/users/{id}")
    IdentityView identity(@PathVariable UUID id) {
        return userService.findById(id).map(IdentityView::from).orElseThrow(AccountNotFoundException::new);
    }

    @GetMapping("/users/{id}/status")
    StatusResponse status(@PathVariable UUID id) {
        UserService.UserStatus status = userService.status(id);
        return new StatusResponse(status.blocked(), status.emailVerified());
    }

    @GetMapping("/users/by-email")
    IdentityView byEmail(@RequestParam String email) {
        return userService.findByEmail(email).map(IdentityView::from).orElseThrow(AccountNotFoundException::new);
    }

    @GetMapping("/users/{id}/email")
    EmailResponse email(@PathVariable UUID id) {
        UserService.EmailInfo info = userService.email(id);
        return new EmailResponse(info.email(), info.emailVerified());
    }

    @GetMapping("/users/emails")
    List<EmailView> emails(@RequestParam List<UUID> ids) {
        return userService.findAllByIds(ids).stream()
                .map(user -> new EmailView(user.getId(), user.getEmail(), user.isEmailVerified()))
                .toList();
    }

    @PostMapping("/users/{id}/email-verified")
    ResponseEntity<Void> markEmailVerified(@PathVariable UUID id) {
        userService.markEmailVerified(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/{id}/profile")
    ProfileResponse profile(@PathVariable UUID id) {
        return profileService.findProfile(id).map(ProfileResponse::from)
                .orElseThrow(ProfileNotFoundException::new);
    }

    @PutMapping("/users/{id}/profile")
    ProfileResponse saveProfile(@PathVariable UUID id, @RequestBody ProfileData profile) {
        return ProfileResponse.from(profileService.saveProfile(id, profile));
    }

    @GetMapping("/users/{id}/kyc/latest")
    KycLatestResponse latestKyc(@PathVariable UUID id) {
        return KycLatestResponse.from(kycService.requireLatestPassport(id));
    }

    /** Binary content with metadata in headers, used for admin view and contract snapshots. */
    @GetMapping("/users/{id}/kyc/{documentId}")
    ResponseEntity<byte[]> kycContent(@PathVariable UUID id, @PathVariable UUID documentId) {
        KycDocumentContent content = kycService.loadContent(id, documentId);
        KycMetadata metadata = content.metadata();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(metadata.contentType()))
                .header("X-Kyc-Id", metadata.id().toString())
                .header("X-Kyc-Content-Type", metadata.contentType())
                .header("X-Kyc-Size-Bytes", Integer.toString(metadata.sizeBytes()))
                .header("X-Kyc-Sha256", metadata.sha256())
                .header("X-Kyc-Uploaded-At", metadata.uploadedAt().toString())
                .body(content.bytes());
    }

    @PostMapping("/kyc/purge")
    ResponseEntity<Void> purgeKyc(@Valid @RequestBody PurgeKycRequest request) {
        kycService.purgeContent(request.documentIds());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/by-phone")
    UserByPhoneResponse byPhone(@RequestParam String phone) {
        return profileService.findUserIdByPhone(phone)
                .map(UserByPhoneResponse::new)
                .orElseThrow(AccountNotFoundException::new);
    }
}
