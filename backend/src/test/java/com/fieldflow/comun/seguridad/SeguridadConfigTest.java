package com.fieldflow.comun.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fieldflow.comun.config.FieldflowProperties;

/** S9 R3-004: sin una duración positiva del token la app no arranca, igual que sin secreto. */
class SeguridadConfigTest {

    private static final String SECRETO = "secreto-de-tests-de-al-menos-32-bytes-0123456789";

    private final SeguridadConfig config = new SeguridadConfig();

    private static FieldflowProperties conDuracion(Duration duracion) {
        return new FieldflowProperties(new FieldflowProperties.Cors(List.of()), null,
                new FieldflowProperties.Jwt(SECRETO, duracion), null);
    }

    @Test
    void duracionNulaImpideArrancar() {
        assertThatThrownBy(() -> config.claveJwt(conDuracion(null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("JWT_DURACION debe ser mayor que cero.");
    }

    @Test
    void duracionCeroImpideArrancar() {
        assertThatThrownBy(() -> config.claveJwt(conDuracion(Duration.ZERO)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("JWT_DURACION debe ser mayor que cero.");
    }

    @Test
    void duracionNegativaImpideArrancar() {
        assertThatThrownBy(() -> config.claveJwt(conDuracion(Duration.ofHours(-1))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("JWT_DURACION debe ser mayor que cero.");
    }

    @Test
    void duracionPositivaYSecretoValidoArrancan() {
        assertThat(config.claveJwt(conDuracion(Duration.ofHours(12)))).isNotNull();
    }

    @Test
    void secretoCortoSigueImpidiendoArrancar() {
        FieldflowProperties props = new FieldflowProperties(new FieldflowProperties.Cors(List.of()), null,
                new FieldflowProperties.Jwt("corto", Duration.ofHours(12)), null);
        assertThatThrownBy(() -> config.claveJwt(props))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Falta JWT_SECRETO o tiene menos de 32 bytes.");
    }
}
