package com.fieldflow.auth.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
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

/** CU-05 S1: reglas de CrearTecnicoRequest y EditarTecnicoRequest con el Validator de jakarta. */
class TecnicoRequestValidacionTest {

    private static final String REGLA = "La contraseña debe tener entre 8 y 72 caracteres, con letras y números.";
    private static final String OBLIGATORIA = "La contraseña es obligatoria.";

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

    private static Map<String, Set<String>> mensajes(Object pedido) {
        return validador.validate(pedido).stream().collect(Collectors.groupingBy(
                v -> v.getPropertyPath().toString(),
                Collectors.mapping(ConstraintViolation::getMessage, Collectors.toSet())));
    }

    private static Map<String, Set<String>> crear(String password) {
        return mensajes(new CrearTecnicoRequest("Ana Pérez", "ana@empresa.com", password));
    }

    private static Map<String, Set<String>> editar(String password) {
        return mensajes(new EditarTecnicoRequest("Ana Pérez", "ana@empresa.com", password));
    }

    @Test
    void crearSinPasswordNulaVaciaOEnBlancoDaSoloObligatoria() {
        for (String p : new String[] { null, "", "   " }) {
            assertThat(crear(p)).as("password=[%s]", p).isEqualTo(Map.of("password", Set.of(OBLIGATORIA)));
        }
    }

    @Test
    void crearConPasswordFueraDeReglaDaElMensajeDeLaRegla() {
        String ñ73Bytes = "ñ".repeat(36) + "1";
        assertThat(ñ73Bytes).hasSize(37);
        assertThat(ñ73Bytes.getBytes(StandardCharsets.UTF_8)).hasSize(73);
        for (String p : new String[] { "abc1234", "abcdefgh", "12345678", "a1" + "x".repeat(71), ñ73Bytes }) {
            assertThat(crear(p)).as("password=[%s]", p).isEqualTo(Map.of("password", Set.of(REGLA)));
        }
    }

    @Test
    void crearConPasswordEnLosLimitesEsValido() {
        String ñ72Bytes = "ñ".repeat(35) + "1a";
        assertThat(ñ72Bytes.getBytes(StandardCharsets.UTF_8)).hasSize(72);
        for (String p : new String[] { "abc12345", "a1" + "x".repeat(70), ñ72Bytes, "Ñandú2024" }) {
            assertThat(crear(p)).as("password=[%s]", p).isEmpty();
        }
    }

    @Test
    void editarSinPasswordNulaOVaciaEsValido() {
        assertThat(editar(null)).isEmpty();
        assertThat(editar("")).isEmpty();
    }

    @Test
    void editarConPasswordFueraDeReglaDaElMensajeDeLaRegla() {
        for (String p : new String[] { "abc1234", "abcdefgh", "12345678", "   ", "a1" + "x".repeat(71),
                "ñ".repeat(36) + "1" }) {
            assertThat(editar(p)).as("password=[%s]", p).isEqualTo(Map.of("password", Set.of(REGLA)));
        }
        assertThat(editar("nueva1234")).isEmpty();
    }

    @Test
    void nombreEnBlancoDaSoloObligatorioYMasDe120DaElMaximo() {
        for (String n : new String[] { null, "", "   " }) {
            assertThat(mensajes(new CrearTecnicoRequest(n, "ana@empresa.com", "abc12345")))
                    .isEqualTo(Map.of("nombre", Set.of("El nombre es obligatorio.")));
            assertThat(mensajes(new EditarTecnicoRequest(n, "ana@empresa.com", null)))
                    .isEqualTo(Map.of("nombre", Set.of("El nombre es obligatorio.")));
        }
        assertThat(mensajes(new CrearTecnicoRequest("a".repeat(121), "ana@empresa.com", "abc12345")))
                .isEqualTo(Map.of("nombre", Set.of("El nombre no puede superar 120 caracteres.")));
        assertThat(mensajes(new EditarTecnicoRequest("a".repeat(121), "ana@empresa.com", null)))
                .isEqualTo(Map.of("nombre", Set.of("El nombre no puede superar 120 caracteres.")));
        assertThat(mensajes(new CrearTecnicoRequest("a".repeat(120), "ana@empresa.com", "abc12345"))).isEmpty();
    }

    @Test
    void emailEnBlancoDaSoloObligatorioYMalFormadoOLargoDaNoValido() {
        for (String e : new String[] { null, "", "   " }) {
            assertThat(mensajes(new CrearTecnicoRequest("Ana", e, "abc12345")))
                    .isEqualTo(Map.of("email", Set.of("El email es obligatorio.")));
            assertThat(mensajes(new EditarTecnicoRequest("Ana", e, null)))
                    .isEqualTo(Map.of("email", Set.of("El email es obligatorio.")));
        }
        String largo = "a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(39);
        for (String e : new String[] { "no-es-un-email", largo }) {
            assertThat(mensajes(new CrearTecnicoRequest("Ana", e, "abc12345")))
                    .isEqualTo(Map.of("email", Set.of("El email no es válido.")));
            assertThat(mensajes(new EditarTecnicoRequest("Ana", e, null)))
                    .isEqualTo(Map.of("email", Set.of("El email no es válido.")));
        }
    }
}
