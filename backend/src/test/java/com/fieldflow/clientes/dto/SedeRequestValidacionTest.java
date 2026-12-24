package com.fieldflow.clientes.dto;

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

/** S1: reglas de SedeRequest con el Validator de jakarta, sin contexto de Spring. */
class SedeRequestValidacionTest {

    private static final String NOMBRE = "Planta Quilmes";
    private static final String DIRECCION = "Av. Calchaquí 1200, Quilmes";
    private static final String CONTACTO = "Marcos Díaz";
    private static final String TELEFONO = "+54 11 4444-1111";

    private static final String NOMBRE_OBLIGATORIO = "El nombre es obligatorio.";
    private static final String NOMBRE_LARGO = "El nombre no puede superar 120 caracteres.";
    private static final String DIRECCION_OBLIGATORIA = "La dirección es obligatoria.";
    private static final String DIRECCION_LARGA = "La dirección no puede superar 240 caracteres.";
    private static final String CONTACTO_LARGO = "El nombre de contacto no puede superar 120 caracteres.";
    private static final String TELEFONO_INVALIDO = "El teléfono de contacto no es válido.";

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

    private static Map<String, Set<String>> mensajesPorCampo(SedeRequest pedido) {
        return validador.validate(pedido).stream().collect(Collectors.groupingBy(
                v -> v.getPropertyPath().toString(),
                Collectors.mapping(ConstraintViolation::getMessage, Collectors.toSet())));
    }

    private static Map<String, Set<String>> errores(String campo, String mensaje) {
        return Map.of(campo, Set.of(mensaje));
    }

    // Pedidos válidos

    @Test
    void pedidoCompletoValidoNoTieneViolaciones() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, TELEFONO))).isEmpty();
    }

    @Test
    void contactoNuloOVacioEsValidoPorqueEsOpcional() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, null, null))).isEmpty();
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, "", ""))).isEmpty();
    }

    // nombre

    @Test
    void nombreNuloVacioOEnBlancoDaSoloObligatorio() {
        for (String nombre : new String[] { null, "", "   " }) {
            assertThat(mensajesPorCampo(new SedeRequest(nombre, DIRECCION, CONTACTO, TELEFONO)))
                    .as("nombre=[%s]", nombre)
                    .isEqualTo(errores("nombre", NOMBRE_OBLIGATORIO));
        }
    }

    @Test
    void nombreEnBlancoDeMasDe120CaracteresDaUnaSolaViolacionDeObligatorio() {
        Set<ConstraintViolation<SedeRequest>> violaciones =
                validador.validate(new SedeRequest(" ".repeat(121), DIRECCION, CONTACTO, TELEFONO));

        assertThat(violaciones).hasSize(1);
        ConstraintViolation<SedeRequest> unica = violaciones.iterator().next();
        assertThat(unica.getPropertyPath().toString()).isEqualTo("nombre");
        assertThat(unica.getMessage()).isEqualTo(NOMBRE_OBLIGATORIO);
    }

    @Test
    void nombreDe120CaracteresEsValidoYDe121NoPuedeSuperar() {
        assertThat(validador.validate(new SedeRequest("n".repeat(120), DIRECCION, CONTACTO, TELEFONO))).isEmpty();
        assertThat(mensajesPorCampo(new SedeRequest("n".repeat(121), DIRECCION, CONTACTO, TELEFONO)))
                .isEqualTo(errores("nombre", NOMBRE_LARGO));
    }

    // direccion

    @Test
    void direccionVaciaDaCampoDireccionConObligatoria() {
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, "", CONTACTO, TELEFONO)))
                .isEqualTo(errores("direccion", DIRECCION_OBLIGATORIA));
    }

    @Test
    void direccionNulaOEnBlancoDaSoloObligatoria() {
        for (String direccion : new String[] { null, "   ", " ".repeat(241) }) {
            assertThat(validador.validate(new SedeRequest(NOMBRE, direccion, CONTACTO, TELEFONO)))
                    .as("direccion de largo %s", direccion == null ? "null" : direccion.length())
                    .hasSize(1);
            assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, direccion, CONTACTO, TELEFONO)))
                    .isEqualTo(errores("direccion", DIRECCION_OBLIGATORIA));
        }
    }

    @Test
    void direccionDe240CaracteresEsValidaYDe241NoPuedeSuperar() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, "d".repeat(240), CONTACTO, TELEFONO))).isEmpty();
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, "d".repeat(241), CONTACTO, TELEFONO)))
                .isEqualTo(errores("direccion", DIRECCION_LARGA));
    }

    // contactoNombre

    @Test
    void contactoNombreDe120CaracteresEsValidoYDe121NoPuedeSuperar() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, "c".repeat(120), TELEFONO))).isEmpty();
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, DIRECCION, "c".repeat(121), TELEFONO)))
                .isEqualTo(errores("contactoNombre", CONTACTO_LARGO));
    }

    // contactoTelefono

    @Test
    void telefonoConLetrasNoEsValido() {
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, "11 4444-ABCD")))
                .isEqualTo(errores("contactoTelefono", TELEFONO_INVALIDO));
    }

    @Test
    void telefonoConCaracteresPermitidosEsValido() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, "+54 (11) 4444-1111"))).isEmpty();
    }

    @Test
    void telefonoConOtrosSimbolosNoEsValido() {
        for (String telefono : new String[] { "11.4444.1111", "11/4444/1111", "4444#1111", "٤٤٤٤١١١١" }) {
            assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, telefono)))
                    .as("telefono=[%s]", telefono)
                    .isEqualTo(errores("contactoTelefono", TELEFONO_INVALIDO));
        }
    }

    @Test
    void telefonoDe6CaracteresEsValidoYDe5NoEsValido() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, "123456"))).isEmpty();
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, "12345")))
                .isEqualTo(errores("contactoTelefono", TELEFONO_INVALIDO));
    }

    @Test
    void telefonoDe40CaracteresEsValidoYDe41NoEsValido() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, "1".repeat(40)))).isEmpty();
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, "1".repeat(41))))
                .isEqualTo(errores("contactoTelefono", TELEFONO_INVALIDO));
    }

    // S6 A: se recorta antes de validar

    @Test
    void telefonoDe5CaracteresConEspacioFinalNoEsValidoPorqueSeRecortaAntesDeValidar() {
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, "12345 ")))
                .isEqualTo(errores("contactoTelefono", TELEFONO_INVALIDO));
        assertThat(mensajesPorCampo(new SedeRequest(NOMBRE, DIRECCION, CONTACTO, " 12345")))
                .isEqualTo(errores("contactoTelefono", TELEFONO_INVALIDO));
    }

    @Test
    void obligatoriosSoloEspaciosDanSoloElMensajeDeObligatorio() {
        assertThat(mensajesPorCampo(new SedeRequest("  ", "  ", CONTACTO, TELEFONO))).isEqualTo(Map.of(
                "nombre", Set.of(NOMBRE_OBLIGATORIO),
                "direccion", Set.of(DIRECCION_OBLIGATORIA)));
    }

    @Test
    void textosConEspaciosAlrededorSonValidosYQuedanRecortados() {
        SedeRequest pedido = new SedeRequest(" Planta ", " Calle 1 ", " Marcos ", " 123456 ");

        assertThat(validador.validate(pedido)).isEmpty();
        assertThat(pedido.nombre()).isEqualTo("Planta");
        assertThat(pedido.direccion()).isEqualTo("Calle 1");
        assertThat(pedido.contactoNombre()).isEqualTo("Marcos");
        assertThat(pedido.contactoTelefono()).isEqualTo("123456");
    }

    @Test
    void contactoEnBlancoQuedaEnNull() {
        SedeRequest pedido = new SedeRequest(NOMBRE, DIRECCION, "   ", "  ");

        assertThat(validador.validate(pedido)).isEmpty();
        assertThat(pedido.contactoNombre()).isNull();
        assertThat(pedido.contactoTelefono()).isNull();
    }

    @Test
    void contactoNombreDe120CaracteresConEspaciosAlrededorEsValido() {
        assertThat(validador.validate(new SedeRequest(NOMBRE, DIRECCION, " " + "c".repeat(120) + " ", TELEFONO)))
                .isEmpty();
    }

    // Varios campos

    @Test
    void variosCamposInvalidosDanUnMensajePorCampo() {
        assertThat(mensajesPorCampo(new SedeRequest("", "d".repeat(241), "c".repeat(121), "abc"))).isEqualTo(Map.of(
                "nombre", Set.of(NOMBRE_OBLIGATORIO),
                "direccion", Set.of(DIRECCION_LARGA),
                "contactoNombre", Set.of(CONTACTO_LARGO),
                "contactoTelefono", Set.of(TELEFONO_INVALIDO)));
    }
}
