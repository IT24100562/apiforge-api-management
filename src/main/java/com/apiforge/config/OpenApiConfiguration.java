package com.apiforge.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

    @Bean
    public OpenAPI apiForgeOpenApi() {
        String bearerScheme = "bearerAuth";
        String apiKeyScheme = "apiKeyAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("APIForge Backend API")
                        .version("1.0.0")
                        .description("API registry with lifecycle management (DRAFT → PUBLISHED → DEPRECATED → RETIRED) "
                                + "and immutable API versions, developer API subscriptions, user and role management, "
                                + "Admin-managed API plans assigned to approved subscriptions, API-key quotas, "
                                + "request logs, and dashboard. "
                                + "Subscription requests are reviewed by admins; API keys can read only catalog entries "
                                + "with an APPROVED subscription for their owner. "
                                + "Approving a subscription assigns the active FREE plan; admins can assign other "
                                + "active plans. API-key detail reads enforce a shared per-subscription daily quota "
                                + "in addition to the per-key rate limit; collection reads use the per-key limit only. "
                                + "Lifecycle changes require an ADMIN JWT and advance one state at a time; "
                                + "subscription enforcement applies only to APIForge catalog access, not upstream execution. "
                                + "APIForge catalogs APIs but does not execute or proxy them."))
                .components(new Components()
                        .addSecuritySchemes(bearerScheme, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT"))
                        .addSecuritySchemes(apiKeyScheme, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-API-Key")))
                .addSecurityItem(new SecurityRequirement().addList(bearerScheme));
    }
}
