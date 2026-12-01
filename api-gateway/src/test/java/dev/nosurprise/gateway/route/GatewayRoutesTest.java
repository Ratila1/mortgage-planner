package dev.nosurprise.gateway.route;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The edge routing table is configuration, but its shape is the public API contract: the first
 * matching route wins, so both the order and the Path predicates of the routes matter.
 * The context starts without any upstream service because the properties locator is offline.
 */
@SpringBootTest(properties = {
        "AUTH_URI=http://auth-service:8081",
        "USER_URI=http://user-service:8082",
        "LOAN_URI=http://loan-service:8096",
        "MORTGAGE_URI=http://mortgage-service:8095",
        "NOTIFICATION_URI=http://notification-service:8093"
})
class GatewayRoutesTest {

    @Autowired
    @Qualifier("routeDefinitionLocator")
    private RouteDefinitionLocator routeDefinitionLocator;

    @Test
    void exposesRoutesInSpecifiedOrder() {
        List<RouteDefinition> routes = routes();

        assertThat(routes).extracting(RouteDefinition::getId).containsExactly(
                "auth",
                "user-me",
                "user-admin",
                "loan",
                "mortgage-calc",
                "mortgage-offers",
                "mortgage-scenarios",
                "notification");
    }

    @Test
    void authAndUserRoutesPointToTheirServices() {
        Map<String, RouteDefinition> routes = routesById();

        assertRoute(routes.get("auth"), "http://auth-service:8081",
                "/api/auth/**", "/oauth2/**", "/login/oauth2/**");
        assertRoute(routes.get("user-me"), "http://user-service:8082",
                "/api/me", "/api/me/**");
        assertRoute(routes.get("user-admin"), "http://user-service:8082",
                "/api/admin/users", "/api/admin/users/**");
    }

    @Test
    void loanRoutesPointToLoanService() {
        Map<String, RouteDefinition> routes = routesById();

        assertRoute(routes.get("loan"), "http://loan-service:8096",
                "/api/loans/**", "/api/loan-types",
                "/api/admin/loan-applications/**", "/api/admin/loan-types/**",
                "/api/admin/credit-history/**", "/api/admin/loan-state-metrics/**");
    }

    @Test
    void mortgageRoutesPointToMortgageService() {
        Map<String, RouteDefinition> routes = routesById();

        assertRoute(routes.get("mortgage-calc"), "http://mortgage-service:8095", "/api/calc/**");
        assertRoute(routes.get("mortgage-offers"), "http://mortgage-service:8095",
                "/api/offers", "/api/admin/offers", "/api/admin/offers/**");
        assertRoute(routes.get("mortgage-scenarios"), "http://mortgage-service:8095", "/api/scenarios/**");
    }

    @Test
    void notificationRoutePointsToNotificationService() {
        Map<String, RouteDefinition> routes = routesById();

        assertRoute(routes.get("notification"), "http://notification-service:8093", "/api/notifications/**");
    }

    private List<RouteDefinition> routes() {
        List<RouteDefinition> routes = routeDefinitionLocator.getRouteDefinitions().collectList().block();
        assertThat(routes).isNotNull();
        return routes;
    }

    private Map<String, RouteDefinition> routesById() {
        return routes().stream().collect(java.util.stream.Collectors.toMap(RouteDefinition::getId,
                Function.identity()));
    }

    private static void assertRoute(RouteDefinition route, String uri, String... pathPatterns) {
        assertThat(route).isNotNull();
        assertThat(route.getUri()).isEqualTo(URI.create(uri));
        assertThat(route.getPredicates()).singleElement()
                .satisfies(predicate -> assertThat(predicate.getName()).isEqualTo("Path"));
        assertThat(pathPatterns(route)).containsExactly(pathPatterns);
    }

    /** Path shortcut args are stored as one comma-separated value, independent of shorthand form. */
    private static List<String> pathPatterns(RouteDefinition route) {
        return route.getPredicates().stream()
                .filter(predicate -> "Path".equals(predicate.getName()))
                .flatMap(predicate -> predicate.getArgs().values().stream())
                .flatMap(argument -> Arrays.stream(argument.split(",")))
                .map(String::trim)
                .filter(pattern -> !pattern.isEmpty())
                .toList();
    }
}
