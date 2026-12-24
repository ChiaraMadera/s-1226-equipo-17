package com.fieldflow.auth.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** S11 A/B: reglas de LoginRequest con el Validator de jakarta, sin contexto de Spring. */
class LoginRequestValidacionTest {

    private static ValidatorFactory fabrica;
    private static Validator validador;

    @BeforeAll
    static void crearValidador() {
        fabrica = Validation.buildDefaultValidatorFactory();
        validador = fabrica.getValidator();
    }

    @AfterAll
    static void cerrarValidador() {
        fabrica.close();
    }

    private static Map<String, Set<String>> mensajesPorCampo(LoginRequest pedido) {
        return validador.validate(pedido).stream().collect(Collectors.groupingBy(
                v -> v.getPropertyPath().toString(),
                Collectors.mapping(ConstraintViolation::getMessage, Collectors.toSet())));
    }

    @Test
    void emailSoloEspaciosDaUnaSolaViolacionDeObligatorio() {
        Set<ConstraintViolation<LoginRequest>> violaciones = validador.validate(new LoginRequest("   ", "secreto-123"));

        assertThat(violaciones).hasSize(1);
        ConstraintViolation<LoginRequest> unica = violaciones.iterator().next();
        assertThat(unica.getPropertyPath().toString()).isEqualTo("email");
        assertThat(unica.getMessage()).isEqualTo("El email es obligatorio.");
    }

    @Test
    void emailVacioYNuloDanSoloObligatorio() {
        assertThat(mensajesPorCampo(new LoginRequest("", "secreto-123")))
                .isEqualTo(Map.of("email", Set.of("El email es obligatorio.")));
        assertThat(mensajesPorCampo(new LoginRequest(null, "secreto-123")))
                .isEqualTo(Map.of("email", Set.of("El email es obligatorio.")));
    }

    @Test
    void emailMalFormadoYPasswordVaciaDanViolacionesEnLosDosCampos() {
        assertThat(mensajesPorCampo(new LoginRequest("no-es-un-email", ""))).isEqualTo(Map.of(
                "email", Set.of("El email no es válido."),
                "password", Set.of("La contraseña es obligatoria.")));
    }

    @Test
    void emailDeMasDe160CaracteresDaNoValidoAunqueFalleLaPassword() {
        // Formato válido por sí solo (parte local de 60, etiquetas de menos de 64): solo el largo lo rechaza.
        String largo = "a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(39);
        assertThat(largo).hasSize(161);
        assertThat(mensajesPorCampo(new LoginRequest(largo, ""))).isEqualTo(Map.of(
                "email", Set.of("El email no es válido."),
                "password", Set.of("La contraseña es obligatoria.")));
    }

    @Test
    void emailDe160CaracteresConFormatoValidoNoTieneViolaciones() {
        String limite = "a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(38);
        assertThat(limite).hasSize(160);
        assertThat(validador.validate(new LoginRequest(limite, "secreto-123"))).isEmpty();
    }

    @Test
    void pedidoValidoNoTieneViolaciones() {
        assertThat(validador.validate(new LoginRequest("ana@empresa.com", "ñ".repeat(36)))).isEmpty();
    }
}
