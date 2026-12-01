package com.rupeek.maid.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI at /swagger-ui.html, spec at /v3/api-docs. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI maidBookingOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Maid Booking API")
                .version("1.0.0")
                .description("Maid discovery and onboarding, instant/scheduled/recurring bookings, "
                        + "per-occurrence payment, and cancellation with refunds."));
    }
}
