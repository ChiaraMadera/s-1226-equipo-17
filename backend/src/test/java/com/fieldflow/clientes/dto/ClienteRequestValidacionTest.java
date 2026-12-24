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

/** CU-02 S2: reglas de ClienteRequest con el Validator de jakarta, sin contexto de Spring. */
class ClienteRequestValidacionTest {

    private static final String NOMBRE = "Frigorífico Sur";
    private static final String EMAIL = "compras@frigosur.com";
    private static final String TELEFONO = "+54 11 5555-0000";

    private static final String NOMBRE_OBLIGATORIO = "El nombre es obligatorio.";
    private static final String NOMBRE_LARGO = "El nombre no puede superar 160 caracteres.";
    private static final String EMAIL_INVALIDO = "El email no es válido.";
    private static final String TELEFONO_INVALIDO = "El teléfono no es válido.";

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

    private static Map<String, Set<String>> mensajesPorCampo(ClienteRequest pedido) {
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
        assertThat(validador.validate(new ClienteRequest(NOMBRE, EMAIL, TELEFONO))).isEmpty();
    }

    @Test
    void emailYTelefonoNulosOVaciosSonValidosPorqueSonOpcionales() {
        assertThat(validador.validate(new ClienteRequest(NOMBRE, null, null))).isEmpty();
        assertThat(validador.validate(new ClienteRequest(NOMBRE, "", ""))).isEmpty();
    }

    // nombre

    @Test
    void nombreNuloVacioOEnBlancoDaSoloObligatorio() {
        for (String nombre : new String[] { null, "", "   " }) {
            assertThat(mensajesPorCampo(new ClienteRequest(nombre, EMAIL, TELEFONO)))
                    .as("nombre=[%s]", nombre)
                    .isEqualTo(errores("nombre", NOMBRE_OBLIGATORIO));
        }
    }

    @Test
    void nombreEnBlancoDeMasDe160CaracteresDaUnaSolaViolacionDeObligatorio() {
        Set<ConstraintViolation<ClienteRequest>> violaciones =
                validador.validate(new ClienteRequest(" ".repeat(161), EMAIL, TELEFONO));

        assertThat(violaciones).hasSize(1);
        ConstraintViolation<ClienteRequest> unica = violaciones.iterator().next();
        assertThat(unica.getPropertyPath().toString()).isEqualTo("nombre");
        assertThat(unica.getMessage()).isEqualTo(NOMBRE_OBLIGATORIO);
    }

    @Test
    void nombreDe160CaracteresEsValidoYDe161NoPuedeSuperar() {
        assertThat(validador.validate(new ClienteRequest("n".repeat(160), EMAIL, TELEFONO))).isEmpty();
        assertThat(mensajesPorCampo(new ClienteRequest("n".repeat(161), EMAIL, TELEFONO)))
                .isEqualTo(errores("nombre", NOMBRE_LARGO));
    }

    // email

    @Test
    void emailSinArrobaNoEsValido() {
        assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, "compras.frigosur.com", TELEFONO)))
                .isEqualTo(errores("email", EMAIL_INVALIDO));
    }

    @Test
    void emailDe160CaracteresEsValidoYDe161NoEsValido() {
        // El formato de @Email limita la parte local a 64 caracteres: se reparte el largo en subdominios.
        String largo160 = "a@" + "b".repeat(60) + "." + "c".repeat(60) + "." + "d".repeat(160 - 2 - 60 - 1 - 60 - 1);
        String largo161 = "a@" + "b".repeat(60) + "." + "c".repeat(60) + "." + "d".repeat(161 - 2 - 60 - 1 - 60 - 1);
        assertThat(largo160).hasSize(160);
        assertThat(largo161).hasSize(161);
        assertThat(validador.validate(new ClienteRequest(NOMBRE, largo160, TELEFONO))).isEmpty();
        assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, largo161, TELEFONO)))
                .isEqualTo(errores("email", EMAIL_INVALIDO));
    }

    // telefono

    @Test
    void telefonoConLetrasNoEsValido() {
        assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, EMAIL, "11 5555-ABCD")))
                .isEqualTo(errores("telefono", TELEFONO_INVALIDO));
    }

    @Test
    void telefonoConCaracteresPermitidosEsValido() {
        assertThat(validador.validate(new ClienteRequest(NOMBRE, EMAIL, "+54 (11) 5555-0000"))).isEmpty();
    }

    @Test
    void telefonoConOtrosSimbolosNoEsValido() {
        for (String telefono : new String[] { "11.5555.0000", "11/5555/0000", "5555#0000" }) {
            assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, EMAIL, telefono)))
                    .as("telefono=[%s]", telefono)
                    .isEqualTo(errores("telefono", TELEFONO_INVALIDO));
        }
    }

    @Test
    void telefonoDe6CaracteresEsValidoYDe5NoEsValido() {
        assertThat(validador.validate(new ClienteRequest(NOMBRE, EMAIL, "123456"))).isEmpty();
        assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, EMAIL, "12345")))
                .isEqualTo(errores("telefono", TELEFONO_INVALIDO));
    }

    @Test
    void telefonoDe40CaracteresEsValidoYDe41NoEsValido() {
        assertThat(validador.validate(new ClienteRequest(NOMBRE, EMAIL, "1".repeat(40)))).isEmpty();
        assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, EMAIL, "1".repeat(41))))
                .isEqualTo(errores("telefono", TELEFONO_INVALIDO));
    }

    // S6 A: se recorta antes de validar

    @Test
    void telefonoDe5CaracteresConEspacioFinalNoEsValidoPorqueSeRecortaAntesDeValidar() {
        assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, EMAIL, "12345 ")))
                .isEqualTo(errores("telefono", TELEFONO_INVALIDO));
        assertThat(mensajesPorCampo(new ClienteRequest(NOMBRE, EMAIL, " 12345")))
                .isEqualTo(errores("telefono", TELEFONO_INVALIDO));
    }

    @Test
    void nombreSoloEspaciosDaSoloElMensajeDeObligatorio() {
        assertThat(mensajesPorCampo(new ClienteRequest("  ", EMAIL, TELEFONO)))
                .isEqualTo(errores("nombre", NOMBRE_OBLIGATORIO));
    }

    @Test
    void textosConEspaciosAlrededorSonValidosYQuedanRecortados() {
        ClienteRequest pedido = new ClienteRequest(" Frigorífico Sur ", " compras@frigosur.com ", " 123456 ");

        assertThat(validador.validate(pedido)).isEmpty();
        assertThat(pedido.nombre()).isEqualTo("Frigorífico Sur");
        assertThat(pedido.email()).isEqualTo("compras@frigosur.com");
        assertThat(pedido.telefono()).isEqualTo("123456");
    }

    @Test
    void opcionalesEnBlancoQuedanEnNull() {
        ClienteRequest pedido = new ClienteRequest(NOMBRE, "   ", "");

        assertThat(validador.validate(pedido)).isEmpty();
        assertThat(pedido.email()).isNull();
        assertThat(pedido.telefono()).isNull();
    }

    @Test
    void nombreDe160CaracteresConEspaciosAlrededorEsValido() {
        assertThat(validador.validate(new ClienteRequest(" " + "n".repeat(160) + " ", EMAIL, TELEFONO))).isEmpty();
    }

    // Varios campos

    @Test
    void variosCamposInvalidosDanUnMensajePorCampo() {
        assertThat(mensajesPorCampo(new ClienteRequest("", "sin-arroba", "abc"))).isEqualTo(Map.of(
                "nombre", Set.of(NOMBRE_OBLIGATORIO),
                "email", Set.of(EMAIL_INVALIDO),
                "telefono", Set.of(TELEFONO_INVALIDO)));
    }
}
