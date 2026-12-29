package com.fieldflow.comun.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/** El reloj de la aplicación decide "hoy" en Buenos Aires (R3-001, decisión del equipo). */
class RelojConfigTest {

    @Test
    void elRelojDeLaAplicacionEstaEnBuenosAires() {
        assertThat(new RelojConfig().reloj().getZone()).isEqualTo(ZoneId.of("America/Argentina/Buenos_Aires"));
    }
}
