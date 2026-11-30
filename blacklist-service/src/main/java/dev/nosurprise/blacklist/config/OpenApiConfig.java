package dev.nosurprise.blacklist.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI: /blacklist/swagger-ui.html. Authorize: bearer — access-токен админа монолита (POST /api/auth/login);
 * serviceKey — X-Service-Key для внутреннего API (через nginx он недоступен, пробовать — напрямую в docker-сети).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI blacklistOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Чёрный список «Тмыв денег»")
                        .version("v1")
                        .description("""
                                Записи чёрного списка: ведёт админ, проверяют другие сервисы (скоринг credit-policy).
                                Админский API — access-токен пользователя с ролью ADMIN; внутренний /internal/** —
                                служебный ключ X-Service-Key."""))
                .components(new Components()
                        .addSecuritySchemes("bearer", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"))
                        .addSecuritySchemes("serviceKey", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER)
                                .name(ServiceKeyFilter.HEADER)))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
