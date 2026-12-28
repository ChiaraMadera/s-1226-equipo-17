package com.fieldflow.equipos.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * CU-04 T1c (R3-001 de la revisión L7): una prueba por cada rama de {@code CodigoValido.Validador.esEspacio} que el test
 * de integración no cubre, con el Validator de jakarta, sin Spring. Los caracteres van en el medio del código, donde
 * {@code trim()} no los quita.
 */
class CodigoValidoTest {

    private static final String ESPACIOS = "El código no puede tener espacios.";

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

    private static Set<ConstraintViolation<EquipoRequest>> violacionesDeCodigo(String codigo) {
        return validador.validateProperty(new EquipoRequest(codigo, "Compresor", null, null, null, null, Map.of()),
                "codigo");
    }

    private static void esRechazado(String codigo) {
        Set<ConstraintViolation<EquipoRequest>> violaciones = violacionesDeCodigo(codigo);
        assertThat(violaciones).as("código %s", codigo.codePoints().mapToObj(Integer::toHexString).toList())
                .extracting(ConstraintViolation::getMessage).containsExactly(ESPACIOS);
    }

    /** Rama {@code c >= 0x200B && c <= 0x200D}: no separador de ancho cero. */
    @Test
    void noSeparadorDeAnchoCeroU200CSeRechaza() {
        esRechazado("COMP\u200C014");
    }

    /** Rama {@code c >= 0x200B && c <= 0x200D}: unión de ancho cero. */
    @Test
    void unionDeAnchoCeroU200DSeRechaza() {
        esRechazado("COMP\u200D014");
    }

    /** Rama {@code c == 0x2060}: unión de palabras. */
    @Test
    void unionDePalabrasU2060SeRechaza() {
        esRechazado("COMP\u2060014");
    }

    /** Rama {@code isWhitespace/isSpaceChar}: separador de línea. */
    @Test
    void separadorDeLineaU2028SeRechaza() {
        esRechazado("COMP\u2028014");
    }

    /** Rama {@code isWhitespace/isSpaceChar}: separador de párrafo. */
    @Test
    void separadorDeParrafoU2029SeRechaza() {
        esRechazado("COMP\u2029014");
    }

    /** Un código válido (con guion, dígitos y letras con tilde) no tiene violaciones. */
    @Test
    void codigoValidoSeAcepta() {
        assertThat(violacionesDeCodigo("comp-014_ñ")).isEmpty();
    }
}
