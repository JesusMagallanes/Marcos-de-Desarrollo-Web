package com.backend.web;

import java.io.IOException;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/** Sirve el bundle de Angular desde classpath:/static. */
@Configuration
public class SpaConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registro) {
        registro.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {

                    @Override
                    protected Resource getResource(String rutaSolicitada, Resource ubicacion) throws IOException {
                        Resource recurso = ubicacion.createRelative(rutaSolicitada);

                        if (recurso.exists() && recurso.isReadable()) {
                            return recurso;
                        }
                        // Una ruta de la API que no existe es un 404, nunca un 200 con
                        // el index.html: quien la llama espera JSON.
                        if (rutaSolicitada.startsWith("api/") || rutaSolicitada.startsWith("actuator/")) {
                            return null;
                        }
                        // Sin bundle (lo sirve nginx, o es desarrollo) no hay nada que dar.
                        Resource indice = new ClassPathResource("/static/index.html");
                        return indice.exists() ? indice : null;
                    }
                });
    }
}
