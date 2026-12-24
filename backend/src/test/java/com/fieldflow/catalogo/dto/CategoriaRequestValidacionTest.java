package com.fieldflow.catalogo.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * CU-13 S1/S5: reglas de entrada de CategoriaRequest y AtributoRequest con el Validator de jakarta, sin Spring.
 * Los campos de un dato se informan como {@code atributos[n].campo}, con n desde 0.
 */
class CategoriaRequestValidacionTest {

    private static final String NOMBRE_OBLIGATORIO = "El nombre es obligatorio.";
    private static final String NOMBRE_LARGO = "El nombre no puede superar 80 caracteres.";
    private static final String MAXIMO_DATOS = "Una categoría admite hasta 15 datos.";
    private static final String DATO_NOMBRE_OBLIGATORIO = "El nombre del dato es obligatorio.";
    private static final String DATO_NOMBRE_LARGO = "El nombre del dato no puede superar 80 caracteres.";
    private static final String DATO_REPETIDO = "Hay dos datos con el mismo nombre.";
    private static final String TIPO_INVALIDO = "El tipo de dato no es válido.";
    private static final String OPCIONES_LISTA =
            "Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.";
    private static final String SOLO_LISTAS = "Solo las listas llevan opciones.";
    private static final String UNIDAD_SOLO_NUMERO = "La unidad solo aplica a datos numéricos.";
    private static final String UNIDAD_LARGA = "La unidad no puede superar 20 caracteres.";
    private static final String OBLIGATORIO_REQUERIDO = "Indica si el dato es obligatorio.";
    /** No están en el issue (señalado en el PR). */
    private static final String DATO_VACIO = "El dato no puede estar vacío.";
    private static final String ID_REPETIDO = "Hay dos datos con el mismo id.";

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

    private static Map<String, Set<String>> errores(CategoriaRequest pedido) {
        return validador.validate(pedido).stream().collect(Collectors.groupingBy(
                v -> v.getPropertyPath().toString(),
                Collectors.mapping(ConstraintViolation::getMessage, Collectors.toSet())));
    }

    private static Map<String, Set<String>> error(String campo, String mensaje) {
        return Map.of(campo, Set.of(mensaje));
    }

    private static CategoriaRequest categoria(AtributoRequest... atributos) {
        return new CategoriaRequest("Maquinaria pesada", Arrays.asList(atributos));
    }

    private static AtributoRequest numero(String nombre, String unidad) {
        return new AtributoRequest(null, nombre, "NUMERO", unidad, null, true);
    }

    private static AtributoRequest texto(String nombre) {
        return new AtributoRequest(null, nombre, "TEXTO", null, null, false);
    }

    private static AtributoRequest lista(String nombre, List<String> opciones) {
        return new AtributoRequest(null, nombre, "LISTA", null, opciones, false);
    }

    private static AtributoRequest dato(String tipo, String unidad, List<String> opciones) {
        return new AtributoRequest(null, "Dato", tipo, unidad, opciones, false);
    }

    private static List<String> opciones(int cantidad) {
        return IntStream.rangeClosed(1, cantidad).mapToObj(i -> "Opción " + i).toList();
    }

    // Pedidos válidos

    @Test
    void ejemploDelIssueEsValido() {
        assertThat(errores(categoria(numero("Horómetro", "h"),
                lista("Combustible", List.of("Diésel", "Nafta", "Eléctrico"))))).isEmpty();
    }

    @Test
    void atributosNuloOVacioEsValidoPorqueEsOpcional() {
        assertThat(errores(new CategoriaRequest("Bombas", null))).isEmpty();
        assertThat(errores(new CategoriaRequest("Bombas", List.of()))).isEmpty();
    }

    @Test
    void losCuatroTiposSonValidos() {
        assertThat(errores(categoria(texto("Ubicación"), numero("Frigorías", null),
                dato("FECHA", null, null), lista("Refrigerante", List.of("R-410A", "R-32"))))).isEmpty();
    }

    // nombre de la categoría

    @Test
    void nombreNuloVacioOEnBlancoDaSoloObligatorio() {
        for (String nombre : new String[] { null, "", "   ", " ".repeat(81) }) {
            assertThat(errores(new CategoriaRequest(nombre, null))).as("nombre=[%s]", nombre)
                    .isEqualTo(error("nombre", NOMBRE_OBLIGATORIO));
        }
    }

    @Test
    void nombreDe80CaracteresEsValidoYDe81NoPuedeSuperar() {
        assertThat(errores(new CategoriaRequest("n".repeat(80), null))).isEmpty();
        assertThat(errores(new CategoriaRequest(" " + "n".repeat(80) + " ", null))).isEmpty();
        assertThat(errores(new CategoriaRequest("n".repeat(81), null))).isEqualTo(error("nombre", NOMBRE_LARGO));
    }

    // atributos: cantidad

    @Test
    void quinceDatosEsValidoYDieciseisNo() {
        List<AtributoRequest> quince = IntStream.rangeClosed(1, 15).mapToObj(i -> texto("Dato " + i)).toList();
        List<AtributoRequest> dieciseis = IntStream.rangeClosed(1, 16).mapToObj(i -> texto("Dato " + i)).toList();
        assertThat(errores(new CategoriaRequest("Bombas", quince))).isEmpty();
        assertThat(errores(new CategoriaRequest("Bombas", dieciseis))).isEqualTo(error("atributos", MAXIMO_DATOS));
    }

    @Test
    void unDatoNuloEnLaListaDa400EnSuPosicion() {
        assertThat(errores(categoria(texto("Ubicación"), null))).isEqualTo(error("atributos[1]", DATO_VACIO));
    }

    // atributos[n].nombre

    @Test
    void nombreDelDatoNuloVacioOEnBlancoDaSoloObligatorio() {
        for (String nombre : new String[] { null, "", "  ", " ".repeat(81) }) {
            assertThat(errores(categoria(texto("Ubicación"), texto(nombre)))).as("nombre=[%s]", nombre)
                    .isEqualTo(error("atributos[1].nombre", DATO_NOMBRE_OBLIGATORIO));
        }
    }

    @Test
    void nombreDelDatoDe80EsValidoYDe81NoPuedeSuperar() {
        assertThat(errores(categoria(texto("n".repeat(80))))).isEmpty();
        assertThat(errores(categoria(texto("n".repeat(81)))))
                .isEqualTo(error("atributos[0].nombre", DATO_NOMBRE_LARGO));
    }

    @Test
    void dosDatosConElMismoNombreSinDistinguirMayusculasNiEspaciosDanRepetidoEnElSegundo() {
        assertThat(errores(categoria(numero("Horómetro", "h"), texto("Ubicación"), texto(" HORÓMETRO "))))
                .isEqualTo(error("atributos[2].nombre", DATO_REPETIDO));
    }

    @Test
    void tresDatosConElMismoNombreMarcanCadaRepeticion() {
        assertThat(errores(categoria(texto("Color"), texto("color"), texto("COLOR")))).isEqualTo(Map.of(
                "atributos[1].nombre", Set.of(DATO_REPETIDO),
                "atributos[2].nombre", Set.of(DATO_REPETIDO)));
    }

    @Test
    void nombresEnBlancoNoCuentanComoRepetidos() {
        assertThat(errores(categoria(texto(""), texto(" ")))).isEqualTo(Map.of(
                "atributos[0].nombre", Set.of(DATO_NOMBRE_OBLIGATORIO),
                "atributos[1].nombre", Set.of(DATO_NOMBRE_OBLIGATORIO)));
    }

    @Test
    void nombresDemasiadoLargosRepetidosSoloDanElMensajeDeLargo() {
        String largo = "n".repeat(81);
        assertThat(errores(categoria(texto(largo), texto(largo)))).isEqualTo(Map.of(
                "atributos[0].nombre", Set.of(DATO_NOMBRE_LARGO),
                "atributos[1].nombre", Set.of(DATO_NOMBRE_LARGO)));
    }

    // atributos[n].id

    @Test
    void elMismoIdDosVecesDaRepetidoEnElSegundo() {
        UUID id = UUID.randomUUID();
        assertThat(errores(categoria(new AtributoRequest(id, "Uno", "TEXTO", null, null, true),
                new AtributoRequest(id, "Dos", "TEXTO", null, null, true))))
                .isEqualTo(error("atributos[1].id", ID_REPETIDO));
    }

    // atributos[n].tipoDato

    @Test
    void tipoNuloODesconocidoNoEsValido() {
        for (String tipo : new String[] { null, "", "COLOR", "numero", "BOOLEANO" }) {
            assertThat(errores(categoria(dato(tipo, null, null)))).as("tipo=[%s]", tipo)
                    .isEqualTo(error("atributos[0].tipoDato", TIPO_INVALIDO));
        }
    }

    @Test
    void tipoInvalidoConOpcionesYUnidadSoloDaElMensajeDelTipo() {
        assertThat(errores(categoria(dato("COLOR", "kg", List.of("A")))))
                .isEqualTo(error("atributos[0].tipoDato", TIPO_INVALIDO));
    }

    // atributos[n].obligatorio

    @Test
    void obligatorioNuloDaIndicaSiEsObligatorio() {
        assertThat(errores(categoria(new AtributoRequest(null, "Ubicación", "TEXTO", null, null, null))))
                .isEqualTo(error("atributos[0].obligatorio", OBLIGATORIO_REQUERIDO));
    }

    // atributos[n].opciones

    @Test
    void listaConDosYVeinteOpcionesEsValida() {
        assertThat(errores(categoria(lista("Combustible", opciones(2))))).isEmpty();
        assertThat(errores(categoria(lista("Combustible", opciones(20))))).isEmpty();
    }

    @Test
    void listaSinOpcionesConUnaOConVeintiunaNoEsValida() {
        List<List<String>> casos = new ArrayList<>();
        casos.add(null);
        casos.add(List.of());
        casos.add(List.of("Diésel"));
        casos.add(opciones(21));
        for (List<String> o : casos) {
            assertThat(errores(categoria(texto("Ubicación"), lista("Combustible", o)))).as("opciones=%s", o)
                    .isEqualTo(error("atributos[1].opciones", OPCIONES_LISTA));
        }
    }

    @Test
    void listaConOpcionesRepetidasSinDistinguirMayusculasNoEsValida() {
        assertThat(errores(categoria(lista("Combustible", List.of("Diésel", " DIÉSEL ", "Nafta")))))
                .isEqualTo(error("atributos[0].opciones", OPCIONES_LISTA));
    }

    @Test
    void listaConUnaOpcionVaciaONulaNoEsValida() {
        assertThat(errores(categoria(lista("Combustible", List.of("Diésel", "  ", "Nafta")))))
                .isEqualTo(error("atributos[0].opciones", OPCIONES_LISTA));
        assertThat(errores(categoria(lista("Combustible", Arrays.asList("Diésel", null, "Nafta")))))
                .isEqualTo(error("atributos[0].opciones", OPCIONES_LISTA));
    }

    @Test
    void opcionDe60CaracteresEsValidaYDe61No() {
        assertThat(errores(categoria(lista("Combustible", List.of("o".repeat(60), "Nafta"))))).isEmpty();
        assertThat(errores(categoria(lista("Combustible", List.of("o".repeat(61), "Nafta")))))
                .isEqualTo(error("atributos[0].opciones", OPCIONES_LISTA));
    }

    @Test
    void otrosTiposConOpcionesDanSoloLasListasLlevanOpciones() {
        for (String tipo : new String[] { "TEXTO", "NUMERO", "FECHA" }) {
            assertThat(errores(categoria(dato(tipo, null, List.of("A", "B"))))).as("tipo=%s", tipo)
                    .isEqualTo(error("atributos[0].opciones", SOLO_LISTAS));
        }
    }

    @Test
    void otrosTiposConListaDeOpcionesVaciaSonValidosPorqueCuentaComoAusente() {
        AtributoRequest a = dato("TEXTO", null, List.of());
        assertThat(errores(categoria(a))).isEmpty();
        assertThat(a.opciones()).isNull();
    }

    // atributos[n].unidad

    @Test
    void unidadEnOtrosTiposDaSoloAplicaANumericos() {
        for (String tipo : new String[] { "TEXTO", "FECHA" }) {
            assertThat(errores(categoria(dato(tipo, "h", null)))).as("tipo=%s", tipo)
                    .isEqualTo(error("atributos[0].unidad", UNIDAD_SOLO_NUMERO));
        }
        assertThat(errores(categoria(dato("LISTA", "h", List.of("A", "B")))))
                .isEqualTo(error("atributos[0].unidad", UNIDAD_SOLO_NUMERO));
        assertThat(errores(categoria(dato("FECHA", "u".repeat(21), null))))
                .isEqualTo(error("atributos[0].unidad", UNIDAD_SOLO_NUMERO));
    }

    @Test
    void unidadNumericaDe20EsValidaYDe21NoPuedeSuperar() {
        assertThat(errores(categoria(numero("Horómetro", "u".repeat(20))))).isEmpty();
        assertThat(errores(categoria(numero("Horómetro", "u".repeat(21)))))
                .isEqualTo(error("atributos[0].unidad", UNIDAD_LARGA));
    }

    @Test
    void unidadEnBlancoCuentaComoAusenteEnCualquierTipo() {
        AtributoRequest fecha = dato("FECHA", "   ", null);
        assertThat(errores(categoria(fecha))).isEmpty();
        assertThat(fecha.unidad()).isNull();
    }

    // Recorte antes de validar

    @Test
    void losTextosSeRecortanAntesDeValidar() {
        AtributoRequest a = new AtributoRequest(null, " Combustible ", " LISTA ", null,
                List.of(" Diésel ", "Nafta "), true);
        AtributoRequest n = new AtributoRequest(null, " Horómetro ", "NUMERO", " h ", null, true);
        CategoriaRequest pedido = new CategoriaRequest(" Maquinaria pesada ", List.of(a, n));

        assertThat(errores(pedido)).isEmpty();
        assertThat(pedido.nombre()).isEqualTo("Maquinaria pesada");
        assertThat(a.nombre()).isEqualTo("Combustible");
        assertThat(a.tipoDato()).isEqualTo("LISTA");
        assertThat(a.opciones()).containsExactly("Diésel", "Nafta");
        assertThat(n.unidad()).isEqualTo("h");
    }

    // Varios errores

    @Test
    void variosErroresDanUnMensajePorCampoConSuPosicion() {
        assertThat(errores(new CategoriaRequest("", List.of(
                texto("Ubicación"),
                dato("TEXTO", "kg", List.of("A", "B")),
                lista("", List.of("Solo una")),
                new AtributoRequest(null, "Otro", "FECHA", null, null, null))))).isEqualTo(Map.of(
                        "nombre", Set.of(NOMBRE_OBLIGATORIO),
                        "atributos[1].unidad", Set.of(UNIDAD_SOLO_NUMERO),
                        "atributos[1].opciones", Set.of(SOLO_LISTAS),
                        "atributos[2].nombre", Set.of(DATO_NOMBRE_OBLIGATORIO),
                        "atributos[2].opciones", Set.of(OPCIONES_LISTA),
                        "atributos[3].obligatorio", Set.of(OBLIGATORIO_REQUERIDO)));
    }
}
