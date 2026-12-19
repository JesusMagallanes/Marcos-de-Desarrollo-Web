package com.backend.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Habilita las tareas periódicas. Cuántas corren a la vez: spring.task.scheduling.pool.size. */
@Configuration
@EnableScheduling
public class TareasConfig {
}
