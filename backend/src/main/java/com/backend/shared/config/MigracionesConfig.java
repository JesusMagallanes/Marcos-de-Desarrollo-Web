package com.backend.shared.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Migra los tres esquemas, cada uno con su historial.
 *
 * <p>Las migraciones de {@code usuarios}, {@code catalogo} y {@code compras}
 * nacieron en servicios separados y las tres empiezan en V1. Juntarlas en una
 * sola numeración obligaría a renombrarlas, y Flyway rechazaría cualquier base
 * ya existente. Con un historial por esquema
 * ({@code <esquema>.flyway_schema_history}) la base de los microservicios sirve
 * tal cual, y se puede volver atrás sin tocarla.
 *
 * <p>Son {@link FlywayMigrationInitializer} y no {@code Flyway} a secas porque
 * Spring Boot reconoce ese tipo y hace que Hibernate espere a que terminen:
 * {@code ddl-auto=validate} necesita las tablas ya creadas.
 *
 * <p>Una migración nueva va en {@code db/migration/<modulo>/}, con el número
 * siguiente de SU módulo.
 */
@Configuration
public class MigracionesConfig {

    private final String url;
    private final String usuario;
    private final String clave;

    public MigracionesConfig(@Value("${spring.datasource.url}") String url,
            @Value("${migraciones.usuario}") String usuario,
            @Value("${migraciones.clave}") String clave) {
        this.url = url;
        this.usuario = usuario;
        this.clave = clave;
    }

    @Bean
    FlywayMigrationInitializer migracionesUsuarios() {
        return migrar("usuarios");
    }

    @Bean
    FlywayMigrationInitializer migracionesCatalogo() {
        return migrar("catalogo");
    }

    @Bean
    FlywayMigrationInitializer migracionesCompras() {
        return migrar("compras");
    }

    /** Conexión propia con el rol dueño: la de la aplicación no puede hacer DDL. */
    private FlywayMigrationInitializer migrar(String modulo) {
        return new FlywayMigrationInitializer(Flyway.configure()
                .dataSource(url, usuario, clave)
                .schemas(modulo)
                .defaultSchema(modulo)
                .createSchemas(true)
                .locations("classpath:db/migration/" + modulo)
                .load());
    }
}
