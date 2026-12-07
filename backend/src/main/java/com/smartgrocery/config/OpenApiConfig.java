package com.smartgrocery.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartGroceryOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Grocery Management API")
                        .version("0.1.0")
                        .description("REST API for Smart Grocery Inventory, FEFO Batch Tracking, OCR Registration, QR Labels, and Barcode Billing.")
                        .contact(new Contact().name("Smart Grocery Engineering")));
    }
}
