package com.fieldflow.comun.paginacion;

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

/** CU-05 S4 y S7 (R4-002): reglas de PaginaRequest con el Validator de jakarta. */
class PaginaRequestValidacionTest {

    private static final String NEGATIVA = "La página no puede ser negativa.";
    private static final String TAMANO = "El tamaño de página debe estar entre 1 y 100.";
    private static final String FUERA_DE_RANGO = "La página está fuera de rango.";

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

    private static Map<String, Set<String>> mensajes(Integer pagina, Integer tamano) {
        return validador.validate(new PaginaRequest(pagina, tamano)).stream().collect(Collectors.groupingBy(
                v -> v.getPropertyPath().toString(),
                Collectors.mapping(ConstraintViolation::getMessage, Collectors.toSet())));
    }

    @Test
    void valoresPorDefectoYEnRangoSonValidos() {
        assertThat(mensajes(null, null)).isEmpty();
        assertThat(mensajes(0, 1)).isEmpty();
        assertThat(mensajes(3, 100)).isEmpty();
    }

    @Test
    void paginaPorTamanoQueSuperaIntegerMaxDaSoloFueraDeRango() {
        assertThat(mensajes(100_000_000, 100)).isEqualTo(Map.of("pagina", Set.of(FUERA_DE_RANGO)));
        // 21_474_837 * 100 = 2_147_483_700 > Integer.MAX_VALUE
        assertThat(mensajes(21_474_837, 100)).isEqualTo(Map.of("pagina", Set.of(FUERA_DE_RANGO)));
        assertThat(mensajes(Integer.MAX_VALUE, 2)).isEqualTo(Map.of("pagina", Set.of(FUERA_DE_RANGO)));
    }

    @Test
    void paginaPorTamanoHastaIntegerMaxEsValida() {
        // 21_474_836 * 100 = 2_147_483_600 <= Integer.MAX_VALUE
        assertThat(mensajes(21_474_836, 100)).isEmpty();
        assertThat(mensajes(Integer.MAX_VALUE, 1)).isEmpty();
    }

    @Test
    void paginaNegativaOTamanoFueraDeRangoConservanSuMensajeUnico() {
        assertThat(mensajes(-1, 20)).isEqualTo(Map.of("pagina", Set.of(NEGATIVA)));
        assertThat(mensajes(0, 0)).isEqualTo(Map.of("tamano", Set.of(TAMANO)));
        assertThat(mensajes(0, 101)).isEqualTo(Map.of("tamano", Set.of(TAMANO)));
        assertThat(mensajes(100_000_000, 101)).isEqualTo(Map.of("tamano", Set.of(TAMANO)));
    }
}
