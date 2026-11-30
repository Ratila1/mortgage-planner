package dev.nosurprise.auth.web;

import dev.nosurprise.auth.client.UserClient;
import dev.nosurprise.auth.client.dto.IdentityDto;
import dev.nosurprise.auth.service.IssuedRefreshToken;
import dev.nosurprise.auth.service.SessionIssuer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;

/**
 * OAuth2 success: provision/link the account through the User internal API, issue a refresh cookie
 * and redirect into the SPA. The access token is obtained by the frontend via POST /api/auth/refresh
 * after the redirect. OAuth HTTP sessions live in Redis, so Auth replicas are interchangeable.
 */
@Component
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationSuccessHandler.class);

    private final UserClient userClient;
    private final SessionIssuer sessionIssuer;
    /** Present only when the OAuth2 client auto-configuration is active (oauth profile). */
    private final org.springframework.beans.factory.ObjectProvider<OAuth2AuthorizedClientRepository> authorizedClients;
    private final String appBaseUrl;

    public OAuth2AuthenticationSuccessHandler(UserClient userClient, SessionIssuer sessionIssuer,
                                              org.springframework.beans.factory.ObjectProvider<OAuth2AuthorizedClientRepository> authorizedClients,
                                              @Value("${app.base-url}") String appBaseUrl) {
        this.userClient = userClient;
        this.sessionIssuer = sessionIssuer;
        this.authorizedClients = authorizedClients;
        this.appBaseUrl = normalizeBaseUrl(appBaseUrl);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        try {
            OAuth2AuthenticationToken oauth = (OAuth2AuthenticationToken) authentication;
            OAuth2User principal = oauth.getPrincipal();
            String registrationId = oauth.getAuthorizedClientRegistrationId();

            String email;
            String providerId;
            boolean providerVerified;
            String provider;
            if ("google".equalsIgnoreCase(registrationId)) {
                provider = "GOOGLE";
                email = attribute(principal, "email");
                providerId = attribute(principal, "sub");
                providerVerified = Boolean.TRUE.equals(principal.getAttribute("email_verified"));
            } else if ("github".equalsIgnoreCase(registrationId)) {
                provider = "GITHUB";
                email = attribute(principal, "email");
                Object id = principal.getAttribute("id");
                providerId = (id == null) ? null : String.valueOf(id);
                providerVerified = true;
                if (email == null || email.isBlank()) {
                    email = fetchGitHubPrimaryEmail(authentication, registrationId, request);
                }
            } else {
                redirectFailure(response, "failed");
                return;
            }

            if (email == null || email.isBlank()) {
                redirectFailure(response, "no_email");
                return;
            }
            if (!providerVerified) {
                redirectFailure(response, "unverified_email");
                return;
            }

            IdentityDto identity = userClient.provisionOAuth(email, provider, providerId, providerVerified);
            if (identity.blocked()) {
                redirectFailure(response, "blocked");
                return;
            }
            IssuedRefreshToken refresh = sessionIssuer.issueRefresh(identity, request.getRemoteAddr());
            response.setHeader("Set-Cookie", AuthController.refreshCookie(refresh.cookieValue(), request));
            response.sendRedirect(appBaseUrl + "/");
        } catch (RuntimeException ex) {
            log.warn("OAuth2 login failed", ex);
            redirectFailure(response, "failed");
        }
    }

    private String fetchGitHubPrimaryEmail(Authentication authentication, String registrationId,
                                           HttpServletRequest request) {
        OAuth2User principal = (authentication instanceof OAuth2AuthenticationToken o) ? o.getPrincipal() : null;
        try {
            OAuth2AuthorizedClientRepository repository = authorizedClients.getIfAvailable();
            if (repository == null) {
                return null;
            }
            OAuth2AuthorizedClient client = repository.loadAuthorizedClient(registrationId, authentication,
                    request);
            if (client == null || client.getAccessToken() == null) {
                return null;
            }
            HttpClient http = HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(3))
                    .build();
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.github.com/user/emails"))
                    .timeout(java.time.Duration.ofSeconds(5))
                    .header("Authorization", "Bearer " + client.getAccessToken().getTokenValue())
                    .header("Accept", "application/vnd.github+json")
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return null;
            }
            var node = new tools.jackson.databind.ObjectMapper().readTree(resp.body());
            String fallback = null;
            for (var entry : node) {
                String candidate = entry.path("email").asText(null);
                if (candidate == null || candidate.isBlank()) {
                    continue;
                }
                boolean verified = entry.path("verified").asBoolean(false);
                boolean primary = entry.path("primary").asBoolean(false);
                String normalized = candidate.trim().toLowerCase(Locale.ROOT);
                if (primary && verified) {
                    return normalized;
                }
                if (verified && fallback == null) {
                    fallback = normalized;
                }
            }
            return fallback;
        } catch (Exception ex) {
            log.warn("Failed to fetch GitHub primary email", ex);
            return null;
        }
    }

    private void redirectFailure(HttpServletResponse response, String code) throws IOException {
        response.sendRedirect(appBaseUrl + "/login?oauthError=" + code);
    }

    private static String attribute(OAuth2User principal, String name) {
        Object value = principal.getAttribute(name);
        return value == null ? null : String.valueOf(value).trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "http://localhost:8080";
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
