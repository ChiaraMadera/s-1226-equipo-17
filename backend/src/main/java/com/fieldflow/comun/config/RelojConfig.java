package com.fieldflow.comun.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reloj de la aplicación. Se inyecta donde haga falta saber qué día es hoy, así los tests pueden fijarlo.
 * <p>
 * "Hoy" se decide en {@link #ZONA} (decisión del equipo): el servidor trabaja en UTC, que a la noche del administrador
 * ya es mañana.
 */
@Configuration(proxyBeanMethods = false)
public class RelojConfig {

    /** Zona en la que se decide qué día es hoy. */
    public static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");

    @Bean
    Clock reloj() {
        return Clock.system(ZONA);
    }
}
