package com.ozerler.marble.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;

@Configuration
@Profile("!prod")
public class SwaggerConfig {

    @Bean
    public OpenAPI marbleErpOpenAPI(@Value("${app.version}") String appVersion) {
        return new OpenAPI()
                .info(new Info()
                        .title("Ozerler Mermer ERP API")
                        .version(appVersion)
                        .description("""
                                JSON endpoints for Tabulator, FilePond, and other clients. \
                                HTML pages and HTMX fragments are not part of this document.
                                """)
                        .contact(new Contact()
                                .name("Ozerler Mermer A.S.")));
    }
}
