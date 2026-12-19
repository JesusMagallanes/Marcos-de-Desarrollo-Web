package com.backend.shared.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Cliente HTTP hacia MercadoPago. Los tiempos de espera son explícitos: sin ellos, una
 * caída de la pasarela deja peticiones colgadas hasta agotar los hilos de la tienda.
 */
@Configuration
public class RestClientConfig {

    @Bean
    RestClient mercadoPagoRestClient(RestClient.Builder builder,
            @Value("${mercadopago.api-url}") String apiUrl) {

        HttpClientSettings ajustes = HttpClientSettings.defaults()
                .withTimeouts(Duration.ofSeconds(5), Duration.ofSeconds(10));

        return builder
                .baseUrl(apiUrl)
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(ajustes))
                .build();
    }
}
