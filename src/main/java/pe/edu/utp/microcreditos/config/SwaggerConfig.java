package pe.edu.utp.microcreditos.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    private static final String BASIC_AUTH =
            "basicAuth";

    @Bean
    public OpenAPI microcreditosOpenApi() {
        SecurityScheme esquemaSeguridad =
                new SecurityScheme()
                        .name(BASIC_AUTH)
                        .type(
                                SecurityScheme.Type.HTTP
                        )
                        .scheme("basic");

        return new OpenAPI()
                .info(
                        new Info()
                                .title(
                                        "API de Microcréditos"
                                )
                                .description(
                                        "Sistema para la gestión "
                                                + "integral de "
                                                + "microcréditos"
                                )
                                .version("1.0.0")
                                .contact(
                                        new Contact()
                                                .name(
                                                        "Equipo "
                                                                + "Microcréditos"
                                                )
                                )
                )
                .addSecurityItem(
                        new SecurityRequirement()
                                .addList(BASIC_AUTH)
                )
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        BASIC_AUTH,
                                        esquemaSeguridad
                                )
                );
    }
}