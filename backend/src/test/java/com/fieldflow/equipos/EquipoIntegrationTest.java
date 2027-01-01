package com.fieldflow.equipos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fieldflow.TestcontainersConfiguration;
import com.fieldflow.auth.Rol;
import com.fieldflow.auth.Usuario;
import com.fieldflow.auth.UsuarioRepository;
import com.fieldflow.clientes.Cliente;
import com.fieldflow.clientes.ClienteRepository;
import com.fieldflow.clientes.Sede;
import com.fieldflow.clientes.SedeRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Criterios de aceptación de backend de CU-04 (issue #4), marcados con {@code CA:}, y CU-04 S3 (cantidadEquipos y 409
 * CATEGORIA_CON_EQUIPOS de CU-13 con equipos reales). Quedan fuera: "veo solo los datos de esa categoría, cada uno con
 * el control de su tipo" (pantalla, T2) y "un equipo dado de baja sigue mostrando sus OT en el historial" (CU-09). De
 * este último se prueba la parte que existe: el equipo dado de baja se sigue consultando. "Un equipo con una OT
 * Asignada → 409 EQUIPO_CON_OT_ABIERTAS" se prueba con OT reales en {@code ordenes.BajaConOtAbiertasIntegrationTest}
 * (CU-06 S7).
 * <p>
 * Usa las categorías de ejemplo de V5 (ids fijos) sin cambiarlas; las pruebas que dan de baja una categoría o cambian
 * sus datos crean categorías propias, que se borran al terminar.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class EquipoIntegrationTest {

    private static final String PASSWORD = "secreto-123";

    private static final String MAQUINARIA = "0c13a000-0000-4000-8000-000000000001";
    private static final String CLIMATIZACION = "0c13a000-0000-4000-8000-000000000002";
    private static final String EJEMPLOS = "'" + MAQUINARIA + "', '" + CLIMATIZACION + "'";
    private static final String HOROMETRO = "0c13b000-0000-4000-8000-000000000101";
    private static final String COMBUSTIBLE = "0c13b000-0000-4000-8000-000000000102";
    private static final String FECHA_FABRICACION = "0c13b000-0000-4000-8000-000000000103";
    private static final String FRIGORIAS = "0c13b000-0000-4000-8000-000000000201";
    private static final String UBICACION = "0c13b000-0000-4000-8000-000000000203";

    private static final Set<String> FORMA_EQUIPO = Set.of("id", "sedeId", "codigo", "nombre", "marca", "modelo",
            "numeroSerie", "categoria", "atributos", "activo");
    private static final Set<String> FORMA_ATRIBUTO = Set.of("atributoId", "nombre", "tipoDato", "unidad", "valor");

    @Autowired
    MockMvc mvc;
    @Autowired
    UsuarioRepository usuarios;
    @Autowired
    ClienteRepository clientes;
    @Autowired
    SedeRepository sedes;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    private String tokenAdmin;
    private Sede planta;
    private Sede deposito;
    private Sede sedeDeBaja;

    @BeforeEach
    void cargarDatos() throws Exception {
        borrarDatos();
        usuarios.deleteAll();
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO));
        Cliente acme = clientes.save(new Cliente("Acme", null, null));
        planta = sedes.save(new Sede(acme.getId(), "Planta Quilmes", "Calle 1", null, null));
        deposito = sedes.save(new Sede(acme.getId(), "Depósito", "Calle 2", null, null));
        Sede baja = new Sede(acme.getId(), "Sede de Baja", "Calle 3", null, null);
        baja.darDeBaja();
        sedeDeBaja = sedes.save(baja);
        tokenAdmin = tokenDe("beto@empresa.com");
    }

    @AfterEach
    void limpiar() {
        borrarDatos();
    }

    /** Equipos, sedes y clientes de esta clase, y las categorías que no son de ejemplo (las crean algunos tests). */
    private void borrarDatos() {
        jdbc.update("delete from equipos");
        jdbc.update("delete from sedes");
        jdbc.update("delete from clientes");
        jdbc.update("delete from tipos_servicio where categoria_id not in (" + EJEMPLOS + ")");
        jdbc.update("delete from atributos_categoria where categoria_id not in (" + EJEMPLOS + ")");
        jdbc.update("delete from categorias where id not in (" + EJEMPLOS + ")");
    }

    private String tokenDe(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asString();
    }

    // --- Pedidos ---

    private static Map<String, Object> equipo(String codigo, String nombre, String categoriaId,
            Map<String, Object> atributos) {
        Map<String, Object> e = new HashMap<>();
        e.put("codigo", codigo);
        e.put("nombre", nombre);
        e.put("categoriaId", categoriaId);
        e.put("marca", "Atlas");
        e.put("modelo", "GA-30");
        e.put("numeroSerie", "AI123456");
        e.put("atributos", atributos);
        return e;
    }

    private static Map<String, Object> valores(Object... claveValor) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < claveValor.length; i += 2) {
            m.put((String) claveValor[i], claveValor[i + 1]);
        }
        return m;
    }

    /** El compresor del ejemplo del issue, en Maquinaria pesada. */
    private static Map<String, Object> compresor(String codigo) {
        return equipo(codigo, "Compresor de tornillo", MAQUINARIA,
                valores(HOROMETRO, 4520.5, COMBUSTIBLE, "Diésel", FECHA_FABRICACION, "2019-05-20"));
    }

    private static String rutaEquipos(Sede sede) {
        return "/api/sedes/" + sede.getId() + "/equipos";
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin));
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido, Object cuerpo) throws Exception {
        return conAdmin(pedido.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String crear(Sede sede, Map<String, Object> cuerpo) throws Exception {
        return leer(conAdmin(post(rutaEquipos(sede)), cuerpo).andExpect(status().isCreated())).get("id").asString();
    }

    /** Crea una categoría propia por la API y devuelve su respuesta (con los ids de sus datos). */
    private JsonNode crearCategoria(String nombre, List<Map<String, Object>> datos) throws Exception {
        return leer(conAdmin(post("/api/categorias"), Map.of("nombre", nombre, "atributos", datos))
                .andExpect(status().isCreated()));
    }

    private static Map<String, Object> dato(String nombre, String tipo, boolean obligatorio) {
        Map<String, Object> d = new HashMap<>();
        d.put("nombre", nombre);
        d.put("tipoDato", tipo);
        d.put("obligatorio", obligatorio);
        if ("LISTA".equals(tipo)) {
            d.put("opciones", List.of("A", "B"));
        }
        return d;
    }

    private static Set<String> campos(JsonNode nodo) {
        return Set.copyOf(nodo.propertyNames());
    }

    private long cantidadEquipos() {
        return jdbc.queryForObject("select count(*) from equipos", Long.class);
    }

    /** La fila guardada, para comprobar que un pedido rechazado no la cambió. */
    private Map<String, Object> fila(String id) {
        return jdbc.queryForMap("select codigo, nombre, marca, modelo, numero_serie, categoria_id, sede_id,"
                + " atributos::text as atributos, activo from equipos where id = ?::uuid", id);
    }

    private static void esError(ResultActions r, int status, String codigo, String mensaje) throws Exception {
        r.andExpect(status().is(status))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.mensaje").value(mensaje));
    }

    /** 400 VALIDACION con un solo campo y su mensaje. */
    private void esValidacion(ResultActions r, String campo, String mensaje) throws Exception {
        esError(r, 400, "VALIDACION", mensaje);
        JsonNode cuerpo = leer(r);
        assertThat(campos(cuerpo.get("campos"))).containsExactly(campo);
        assertThat(cuerpo.get("campos").get(campo).asString()).isEqualTo(mensaje);
    }

    /** Un 409 sin campos. */
    private void esConflicto(ResultActions r, String codigo, String mensaje) throws Exception {
        esError(r, 409, codigo, mensaje);
        assertThat(leer(r).get("campos").isEmpty()).isTrue();
    }

    private List<String> codigos(JsonNode pagina) {
        return pagina.get("contenido").valueStream().map(n -> n.get("codigo").asString()).toList();
    }

    // --- Crear ---

    /**
     * CA: con sede y categoría activas, crear con código "comp-014", nombre y los datos obligatorios → 201 con el código
     * guardado como COMP-014, la categoría y los datos con sus valores (todos los datos activos, en su orden).
     */
    @Test
    void crearDa201ConCodigoEnMayusculasCategoriaYDatosConSusValores() throws Exception {
        ResultActions r = conAdmin(post(rutaEquipos(planta)), compresor("comp-014"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sedeId").value(planta.getId().toString()))
                .andExpect(jsonPath("$.codigo").value("COMP-014"))
                .andExpect(jsonPath("$.nombre").value("Compresor de tornillo"))
                .andExpect(jsonPath("$.marca").value("Atlas"))
                .andExpect(jsonPath("$.modelo").value("GA-30"))
                .andExpect(jsonPath("$.numeroSerie").value("AI123456"))
                .andExpect(jsonPath("$.categoria.id").value(MAQUINARIA))
                .andExpect(jsonPath("$.categoria.nombre").value("Maquinaria pesada"))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.atributos.length()").value(3))
                .andExpect(jsonPath("$.atributos[0].atributoId").value(HOROMETRO))
                .andExpect(jsonPath("$.atributos[0].nombre").value("Horómetro"))
                .andExpect(jsonPath("$.atributos[0].tipoDato").value("NUMERO"))
                .andExpect(jsonPath("$.atributos[0].unidad").value("h"))
                .andExpect(jsonPath("$.atributos[0].valor").value(4520.5))
                .andExpect(jsonPath("$.atributos[1].atributoId").value(COMBUSTIBLE))
                .andExpect(jsonPath("$.atributos[1].nombre").value("Combustible"))
                .andExpect(jsonPath("$.atributos[1].tipoDato").value("LISTA"))
                .andExpect(jsonPath("$.atributos[1].valor").value("Diésel"))
                .andExpect(jsonPath("$.atributos[2].atributoId").value(FECHA_FABRICACION))
                .andExpect(jsonPath("$.atributos[2].tipoDato").value("FECHA"))
                .andExpect(jsonPath("$.atributos[2].valor").value("2019-05-20"));
        JsonNode creado = leer(r);
        assertThat(campos(creado)).isEqualTo(FORMA_EQUIPO);
        assertThat(campos(creado.get("categoria"))).isEqualTo(Set.of("id", "nombre"));
        creado.get("atributos").forEach(a -> assertThat(campos(a)).isEqualTo(FORMA_ATRIBUTO));
        assertThat(creado.get("atributos").get(1).get("unidad").isNull()).isTrue();
        String id = creado.get("id").asString();
        r.andExpect(header().string("Location", "/api/equipos/" + id));

        JsonNode consultado = leer(conAdmin(get("/api/equipos/" + id)).andExpect(status().isOk()));
        assertThat(consultado).isEqualTo(creado);
        assertThat(fila(id).get("codigo")).isEqualTo("COMP-014");
    }

    /** Solo el dato obligatorio: los demás datos activos vienen con valor null; los opcionales comunes, vacíos. */
    @Test
    void crearSoloConLoObligatorioDevuelveLosDemasDatosConValorNull() throws Exception {
        Map<String, Object> cuerpo = equipo("C-1", "Compresor", MAQUINARIA,
                valores(HOROMETRO, 10, COMBUSTIBLE, null, FECHA_FABRICACION, ""));
        cuerpo.put("marca", "  ");
        cuerpo.remove("modelo");
        cuerpo.put("numeroSerie", null);
        JsonNode creado = leer(conAdmin(post(rutaEquipos(planta)), cuerpo).andExpect(status().isCreated()));

        assertThat(creado.get("marca").isNull()).isTrue();
        assertThat(creado.get("modelo").isNull()).isTrue();
        assertThat(creado.get("numeroSerie").isNull()).isTrue();
        assertThat(creado.get("atributos").get(0).get("valor").asInt()).isEqualTo(10);
        assertThat(creado.get("atributos").get(1).get("valor").isNull()).isTrue();
        assertThat(creado.get("atributos").get(2).get("valor").isNull()).isTrue();
        assertThat(fila(creado.get("id").asString()).get("atributos").toString()).doesNotContain(COMBUSTIBLE)
                .doesNotContain(FECHA_FABRICACION);
    }

    /** CA: código ya usado por otro equipo → 409 CODIGO_DUPLICADO y no se crea nada (también en otra sede). */
    @Test
    void codigoYaUsadoDa409CodigoDuplicadoYNoCreaNada() throws Exception {
        crear(planta, compresor("COMP-014"));

        esConflicto(conAdmin(post(rutaEquipos(planta)), compresor("comp-014")), "CODIGO_DUPLICADO",
                "Ya existe un equipo con ese código.");
        esConflicto(conAdmin(post(rutaEquipos(deposito)), compresor(" Comp-014 ")), "CODIGO_DUPLICADO",
                "Ya existe un equipo con ese código.");
        assertThat(cantidadEquipos()).isEqualTo(1);
    }

    /** El código es único en todo el sistema: tampoco se reutiliza el de un equipo dado de baja. */
    @Test
    void codigoDeUnEquipoDadoDeBajaTambienEsDuplicado() throws Exception {
        String id = crear(planta, compresor("COMP-014"));
        conAdmin(delete("/api/equipos/" + id)).andExpect(status().isNoContent());

        esConflicto(conAdmin(post(rutaEquipos(planta)), compresor("COMP-014")), "CODIGO_DUPLICADO",
                "Ya existe un equipo con ese código.");
        assertThat(cantidadEquipos()).isEqualTo(1);
    }

    /** CA: código con espacios → 400 en codigo con "El código no puede tener espacios." y no se guarda. */
    /**
     * A1 (verificador): un espacio no separable (U+00A0, U+2007, U+202F) o de ancho cero (U+200B, U+FEFF) también es
     * un espacio; trim() no los quita.
     */
    @Test
    void codigoConEspacioNoSeparableDa400() throws Exception {
        for (String codigo : List.of("COMP\u00A0014", "COMP-014\u00A0", "COMP\u2007014", "COMP\u202F014",
                "COMP\u200B014", "\uFEFFCOMP-014")) {
            esValidacion(conAdmin(post(rutaEquipos(planta)), compresor(codigo)), "codigo",
                    "El código no puede tener espacios.");
        }
        assertThat(cantidadEquipos()).isZero();
    }

    @Test
    void codigoConEspaciosDa400EnCodigoYNoGuardaNada() throws Exception {
        esValidacion(conAdmin(post(rutaEquipos(planta)), compresor("COMP 014")), "codigo",
                "El código no puede tener espacios.");
        assertThat(cantidadEquipos()).isZero();
    }

    @Test
    void codigoVacioOLargoDa400EnCodigoYNoGuardaNada() throws Exception {
        esValidacion(conAdmin(post(rutaEquipos(planta)), compresor("  ")), "codigo", "El código es obligatorio.");
        Map<String, Object> sinCodigo = compresor("X");
        sinCodigo.remove("codigo");
        esValidacion(conAdmin(post(rutaEquipos(planta)), sinCodigo), "codigo", "El código es obligatorio.");
        esValidacion(conAdmin(post(rutaEquipos(planta)), compresor("A".repeat(41))), "codigo",
                "El código no puede superar 40 caracteres.");
        conAdmin(post(rutaEquipos(planta)), compresor("a".repeat(40))).andExpect(status().isCreated());
        assertThat(cantidadEquipos()).isEqualTo(1);
    }

    /** CA: nombre vacío → 400 con "El nombre es obligatorio.". */
    @Test
    void nombreVacioDa400EnNombreYNoGuardaNada() throws Exception {
        Map<String, Object> cuerpo = compresor("C-1");
        cuerpo.put("nombre", "");
        esValidacion(conAdmin(post(rutaEquipos(planta)), cuerpo), "nombre", "El nombre es obligatorio.");
        cuerpo.put("nombre", "N".repeat(121));
        esValidacion(conAdmin(post(rutaEquipos(planta)), cuerpo), "nombre",
                "El nombre no puede superar 120 caracteres.");
        assertThat(cantidadEquipos()).isZero();
    }

    @Test
    void marcaModeloYNumeroDeSerieDeMasDe80Da400EnSuCampo() throws Exception {
        Map<String, Object> cuerpo = compresor("C-1");
        cuerpo.put("marca", "M".repeat(81));
        esValidacion(conAdmin(post(rutaEquipos(planta)), cuerpo), "marca", "La marca no puede superar 80 caracteres.");
        cuerpo = compresor("C-1");
        cuerpo.put("modelo", "M".repeat(81));
        esValidacion(conAdmin(post(rutaEquipos(planta)), cuerpo), "modelo",
                "El modelo no puede superar 80 caracteres.");
        cuerpo = compresor("C-1");
        cuerpo.put("numeroSerie", "S".repeat(81));
        esValidacion(conAdmin(post(rutaEquipos(planta)), cuerpo), "numeroSerie",
                "El número de serie no puede superar 80 caracteres.");
        assertThat(cantidadEquipos()).isZero();
    }

    @Test
    void crearSinCategoriaDa400EnCategoriaId() throws Exception {
        Map<String, Object> cuerpo = compresor("C-1");
        cuerpo.remove("categoriaId");
        esValidacion(conAdmin(post(rutaEquipos(planta)), cuerpo), "categoriaId", "La categoría es obligatoria.");
        assertThat(cantidadEquipos()).isZero();
    }

    // --- Datos de la categoría ---

    /** CA: un dato obligatorio sin valor → 400 en atributos.{id} con "El dato 'Horómetro' es obligatorio.". */
    @Test
    void datoObligatorioSinValorDa400EnSuCampoYNoGuardaNada() throws Exception {
        String mensaje = "El dato 'Horómetro' es obligatorio.";
        for (Map<String, Object> atributos : List.of(valores(COMBUSTIBLE, "Diésel"), valores(HOROMETRO, null),
                valores(HOROMETRO, ""), valores(HOROMETRO, "   "))) {
            esValidacion(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Compresor", MAQUINARIA, atributos)),
                    "atributos." + HOROMETRO, mensaje);
        }
        Map<String, Object> sinAtributos = equipo("C-1", "Compresor", MAQUINARIA, null);
        esValidacion(conAdmin(post(rutaEquipos(planta)), sinAtributos), "atributos." + HOROMETRO, mensaje);
        assertThat(cantidadEquipos()).isZero();
    }

    /** CA: un dato numérico con "abc" → 400 con "El dato 'Horómetro' debe ser un número válido.". */
    @Test
    void datoNumericoInvalidoDa400EnSuCampoYNoGuardaNada() throws Exception {
        String mensaje = "El dato 'Horómetro' debe ser un número válido.";
        for (Object valor : List.<Object>of("abc", "12", 1.2345, 1234567890, true, List.of(1), Map.of("v", 1))) {
            esValidacion(conAdmin(post(rutaEquipos(planta)),
                    equipo("C-1", "Compresor", MAQUINARIA, valores(HOROMETRO, valor))), "atributos." + HOROMETRO,
                    mensaje);
        }
        assertThat(cantidadEquipos()).isZero();
    }

    /**
     * R3-001: el número se lee exacto (ValorExacto). 1.0000000000000001 tiene 16 decimales: como double sería 1.0 y se
     * aceptaría. Se envía el JSON a mano para que ningún serializador lo redondee.
     */
    @Test
    void datoNumericoConMasDecimalesQueUnDoubleSeLeeExactoYDa400() throws Exception {
        String cuerpo = "{\"codigo\":\"C-1\",\"nombre\":\"Compresor\",\"categoriaId\":\"" + MAQUINARIA
                + "\",\"atributos\":{\"" + HOROMETRO + "\":1.0000000000000001}}";
        esValidacion(conAdmin(post(rutaEquipos(planta)).contentType(MediaType.APPLICATION_JSON).content(cuerpo)),
                "atributos." + HOROMETRO, "El dato 'Horómetro' debe ser un número válido.");
        assertThat(cantidadEquipos()).isZero();
    }

    /** Hasta 9 dígitos enteros y 3 decimales; los ceros de más a la derecha no cuentan. */
    @Test
    void datoNumericoEnElLimiteSeAcepta() throws Exception {
        JsonNode creado = leer(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Compresor", MAQUINARIA,
                valores(HOROMETRO, new java.math.BigDecimal("-999999999.999")))).andExpect(status().isCreated()));
        assertThat(creado.get("atributos").get(0).get("valor").decimalValue())
                .isEqualByComparingTo("-999999999.999");
        conAdmin(post(rutaEquipos(planta)), equipo("C-2", "Compresor", MAQUINARIA,
                valores(HOROMETRO, new java.math.BigDecimal("12.5000")))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.atributos[0].valor").value(12.5));
    }

    /** CA: un dato de lista con una opción que no existe → 400 con "El dato 'Combustible' tiene una opción no válida.". */
    @Test
    void datoDeListaConOpcionInexistenteDa400EnSuCampoYNoGuardaNada() throws Exception {
        for (Object valor : List.<Object>of("Gasoil", "diésel", 3)) {
            esValidacion(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Compresor", MAQUINARIA,
                    valores(HOROMETRO, 1, COMBUSTIBLE, valor))), "atributos." + COMBUSTIBLE,
                    "El dato 'Combustible' tiene una opción no válida.");
        }
        assertThat(cantidadEquipos()).isZero();
    }

    @Test
    void datoDeFechaInvalidaDa400EnSuCampoYNoGuardaNada() throws Exception {
        for (Object valor : List.<Object>of("2019-02-30", "20-05-2019", "2019-5-20", "2019-05-20T10:00:00Z",
                20190520)) {
            esValidacion(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Compresor", MAQUINARIA,
                    valores(HOROMETRO, 1, FECHA_FABRICACION, valor))), "atributos." + FECHA_FABRICACION,
                    "El dato 'Fecha de fabricación' debe ser una fecha válida.");
        }
        assertThat(cantidadEquipos()).isZero();
    }

    @Test
    void datoDeTextoDeMasDe200CaracteresDa400EnSuCampo() throws Exception {
        esValidacion(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Split", CLIMATIZACION,
                valores(FRIGORIAS, 3000, UBICACION, "U".repeat(201)))), "atributos." + UBICACION,
                "El dato 'Ubicación' no puede superar 200 caracteres.");
        assertThat(cantidadEquipos()).isZero();
        conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Split", CLIMATIZACION,
                valores(FRIGORIAS, 3000, UBICACION, "  " + "U".repeat(200) + "  "))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.atributos[2].valor").value("U".repeat(200)));
    }

    /** Decisión (no está en el issue): un dato TEXTO solo acepta un texto JSON. */
    @Test
    void datoDeTextoQueNoEsTextoDa400EnSuCampo() throws Exception {
        esValidacion(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Split", CLIMATIZACION,
                valores(FRIGORIAS, 3000, UBICACION, 12))), "atributos." + UBICACION,
                "El dato 'Ubicación' debe ser un texto.");
        assertThat(cantidadEquipos()).isZero();
    }

    /**
     * CA: una clave de atributos que no pertenece a la categoría → 400 y no se guarda. Vale para un id inventado, un
     * dato de otra categoría y algo que no es un id.
     */
    @Test
    void claveQueNoEsDatoDeLaCategoriaDa400EnSuCampoYNoGuardaNada() throws Exception {
        for (String clave : List.of(UUID.randomUUID().toString(), FRIGORIAS, "horometro")) {
            Map<String, Object> atributos = valores(HOROMETRO, 1, clave, "x");
            esValidacion(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Compresor", MAQUINARIA, atributos)),
                    "atributos." + clave, "El dato " + clave + " no pertenece a la categoría.");
        }
        assertThat(cantidadEquipos()).isZero();
    }

    /** Varios datos con error: uno por campo, y el mensaje general es el del primero en el orden de la categoría. */
    @Test
    void variosDatosConErrorSeInformanCadaUnoEnSuCampo() throws Exception {
        String ajeno = UUID.randomUUID().toString();
        JsonNode cuerpo = leer(conAdmin(post(rutaEquipos(planta)), equipo("C-1", "Compresor", MAQUINARIA,
                valores(ajeno, 1, COMBUSTIBLE, "Gasoil"))).andExpect(status().isBadRequest()));
        assertThat(cuerpo.get("codigo").asString()).isEqualTo("VALIDACION");
        assertThat(cuerpo.get("mensaje").asString()).isEqualTo("El dato 'Horómetro' es obligatorio.");
        assertThat(campos(cuerpo.get("campos"))).isEqualTo(
                Set.of("atributos." + HOROMETRO, "atributos." + COMBUSTIBLE, "atributos." + ajeno));
        assertThat(cuerpo.get("campos").get("atributos." + ajeno).asString())
                .isEqualTo("El dato " + ajeno + " no pertenece a la categoría.");
        assertThat(cantidadEquipos()).isZero();
    }

    /** Un dato quitado de la categoría ya no es un dato activo: su clave no se acepta. */
    @Test
    void datoDadoDeBajaEnLaCategoriaNoSeAcepta() throws Exception {
        JsonNode categoria = crearCategoria("Bombas", List.of(dato("Caudal", "NUMERO", false),
                dato("Sello", "TEXTO", false)));
        String id = categoria.get("id").asString();
        String caudal = categoria.get("atributos").get(0).get("id").asString();
        String sello = categoria.get("atributos").get(1).get("id").asString();
        conAdmin(put("/api/categorias/" + id), Map.of("nombre", "Bombas",
                "atributos", List.of(Map.of("id", caudal, "nombre", "Caudal", "tipoDato", "NUMERO",
                        "obligatorio", false)))).andExpect(status().isOk());

        esValidacion(conAdmin(post(rutaEquipos(planta)), equipo("B-1", "Bomba", id, valores(sello, "x"))),
                "atributos." + sello, "El dato " + sello + " no pertenece a la categoría.");
        assertThat(cantidadEquipos()).isZero();
    }

    // --- Sede y categoría ---

    /** CA: una categoría dada de baja → 409 CATEGORIA_INACTIVA. */
    @Test
    void crearEnCategoriaDadaDeBajaDa409CategoriaInactivaYNoCreaNada() throws Exception {
        String id = crearCategoria("Bombas", List.of()).get("id").asString();
        conAdmin(delete("/api/categorias/" + id)).andExpect(status().isNoContent());

        esConflicto(conAdmin(post(rutaEquipos(planta)), equipo("B-1", "Bomba", id, null)), "CATEGORIA_INACTIVA",
                "La categoría está dada de baja.");
        assertThat(cantidadEquipos()).isZero();
    }

    /** CA: un categoriaId inexistente → 404 CATEGORIA_NO_ENCONTRADA. */
    @Test
    void crearConCategoriaInexistenteDa404CategoriaNoEncontrada() throws Exception {
        esError(conAdmin(post(rutaEquipos(planta)), equipo("B-1", "Bomba", UUID.randomUUID().toString(), null)),
                404, "CATEGORIA_NO_ENCONTRADA", "La categoría no existe.");
        assertThat(cantidadEquipos()).isZero();
    }

    /** CA: una sede dada de baja → 409 SEDE_INACTIVA. */
    @Test
    void crearEnSedeDadaDeBajaDa409SedeInactivaYNoCreaNada() throws Exception {
        esConflicto(conAdmin(post(rutaEquipos(sedeDeBaja)), compresor("C-1")), "SEDE_INACTIVA",
                "La sede está dada de baja.");
        assertThat(cantidadEquipos()).isZero();
    }

    @Test
    void sedeInexistenteDa404SedeNoEncontradaAlCrearYAlListar() throws Exception {
        String ruta = "/api/sedes/" + UUID.randomUUID() + "/equipos";
        esError(conAdmin(post(ruta), compresor("C-1")), 404, "SEDE_NO_ENCONTRADA", "La sede no existe.");
        esError(conAdmin(get(ruta)), 404, "SEDE_NO_ENCONTRADA", "La sede no existe.");
        assertThat(cantidadEquipos()).isZero();
    }

    // --- Editar ---

    /** CA: editar conservando su propio código → 200 (no es duplicado). Los opcionales omitidos quedan vacíos. */
    @Test
    void editarConservandoSuCodigoDa200YReemplazaTodosLosCampos() throws Exception {
        String id = crear(planta, compresor("COMP-014"));
        Map<String, Object> cuerpo = equipo("comp-014", "Compresor a pistón", null,
                valores(HOROMETRO, 5000, COMBUSTIBLE, "Nafta"));
        cuerpo.remove("marca");
        cuerpo.remove("modelo");
        cuerpo.remove("numeroSerie");

        JsonNode editado = leer(conAdmin(put("/api/equipos/" + id), cuerpo).andExpect(status().isOk()));
        assertThat(editado.get("codigo").asString()).isEqualTo("COMP-014");
        assertThat(editado.get("nombre").asString()).isEqualTo("Compresor a pistón");
        assertThat(editado.get("marca").isNull()).isTrue();
        assertThat(editado.get("modelo").isNull()).isTrue();
        assertThat(editado.get("numeroSerie").isNull()).isTrue();
        assertThat(editado.get("sedeId").asString()).isEqualTo(planta.getId().toString());
        assertThat(editado.get("atributos").get(0).get("valor").asInt()).isEqualTo(5000);
        assertThat(editado.get("atributos").get(1).get("valor").asString()).isEqualTo("Nafta");
        assertThat(editado.get("atributos").get(2).get("valor").isNull()).isTrue();
        assertThat(leer(conAdmin(get("/api/equipos/" + id)))).isEqualTo(editado);
    }

    /** CA: intentar cambiar la categoría → 400 con "La categoría no se puede cambiar." y no cambia nada. */
    @Test
    void editarCambiandoLaCategoriaDa400EnCategoriaIdYNoCambiaNada() throws Exception {
        String id = crear(planta, compresor("COMP-014"));
        Map<String, Object> antes = fila(id);

        esValidacion(conAdmin(put("/api/equipos/" + id), equipo("COMP-014", "Otro", CLIMATIZACION,
                valores(FRIGORIAS, 1))), "categoriaId", "La categoría no se puede cambiar.");
        assertThat(fila(id)).isEqualTo(antes);
        conAdmin(put("/api/equipos/" + id), compresor("COMP-014")).andExpect(status().isOk());
    }

    @Test
    void editarConElCodigoDeOtroEquipoDa409CodigoDuplicadoYNoCambiaNada() throws Exception {
        crear(planta, compresor("COMP-014"));
        String id = crear(planta, compresor("COMP-015"));
        Map<String, Object> antes = fila(id);

        esConflicto(conAdmin(put("/api/equipos/" + id), compresor("comp-014")), "CODIGO_DUPLICADO",
                "Ya existe un equipo con ese código.");
        assertThat(fila(id)).isEqualTo(antes);
    }

    @Test
    void editarConUnDatoInvalidoDa400YNoCambiaNada() throws Exception {
        String id = crear(planta, compresor("COMP-014"));
        Map<String, Object> antes = fila(id);

        esValidacion(conAdmin(put("/api/equipos/" + id), equipo("COMP-014", "Compresor", null,
                valores(HOROMETRO, "abc"))), "atributos." + HOROMETRO,
                "El dato 'Horómetro' debe ser un número válido.");
        assertThat(fila(id)).isEqualTo(antes);
    }

    @Test
    void equipoInexistenteDa404EquipoNoEncontrado() throws Exception {
        String ruta = "/api/equipos/" + UUID.randomUUID();
        esError(conAdmin(get(ruta)), 404, "EQUIPO_NO_ENCONTRADO", "El equipo no existe.");
        esError(conAdmin(put(ruta), compresor("C-1")), 404, "EQUIPO_NO_ENCONTRADO", "El equipo no existe.");
        esError(conAdmin(delete(ruta)), 404, "EQUIPO_NO_ENCONTRADO", "El equipo no existe.");
        assertThat(cantidadEquipos()).isZero();
    }

    /**
     * Propuesta del issue: si la categoría agrega un dato obligatorio después, el equipo sigue funcionando (se consulta
     * con ese dato en null) y el dato se exige la próxima vez que se edite.
     */
    @Test
    void datoObligatorioAgregadoDespuesSeExigeAlEditar() throws Exception {
        JsonNode categoria = crearCategoria("Bombas", List.of(dato("Caudal", "NUMERO", false)));
        String categoriaId = categoria.get("id").asString();
        String caudal = categoria.get("atributos").get(0).get("id").asString();
        String id = crear(planta, equipo("B-1", "Bomba", categoriaId, valores(caudal, 12)));
        JsonNode nueva = leer(conAdmin(put("/api/categorias/" + categoriaId), Map.of("nombre", "Bombas",
                "atributos", List.of(Map.of("id", caudal, "nombre", "Caudal", "tipoDato", "NUMERO",
                        "obligatorio", false), dato("Presión", "NUMERO", true)))).andExpect(status().isOk()));
        String presion = nueva.get("atributos").get(1).get("id").asString();

        conAdmin(get("/api/equipos/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.atributos.length()").value(2))
                .andExpect(jsonPath("$.atributos[1].atributoId").value(presion))
                .andExpect(jsonPath("$.atributos[1].valor").isEmpty());
        esValidacion(conAdmin(put("/api/equipos/" + id), equipo("B-1", "Bomba", null, valores(caudal, 12))),
                "atributos." + presion, "El dato 'Presión' es obligatorio.");
        conAdmin(put("/api/equipos/" + id), equipo("B-1", "Bomba", null, valores(caudal, 12, presion, 3)))
                .andExpect(status().isOk());
    }

    /**
     * ADR 0004: el valor de un dato que se quita de la categoría se conserva en el equipo (no se muestra), también al
     * editar el equipo, y vuelve a verse si el dato se reactiva con su id.
     */
    @Test
    void elValorDeUnDatoQuitadoSeConservaYVuelveAlReactivarlo() throws Exception {
        JsonNode categoria = crearCategoria("Bombas", List.of(dato("Caudal", "NUMERO", false),
                dato("Sello", "TEXTO", false)));
        String categoriaId = categoria.get("id").asString();
        String caudal = categoria.get("atributos").get(0).get("id").asString();
        String sello = categoria.get("atributos").get(1).get("id").asString();
        String id = crear(planta, equipo("B-1", "Bomba", categoriaId, valores(caudal, 12, sello, "Mecánico")));
        Map<String, Object> soloCaudal = Map.of("id", caudal, "nombre", "Caudal", "tipoDato", "NUMERO",
                "obligatorio", false);
        conAdmin(put("/api/categorias/" + categoriaId), Map.of("nombre", "Bombas", "atributos", List.of(soloCaudal)))
                .andExpect(status().isOk());

        conAdmin(get("/api/equipos/" + id)).andExpect(jsonPath("$.atributos.length()").value(1));
        conAdmin(put("/api/equipos/" + id), equipo("B-1", "Bomba", null, valores(caudal, 15)))
                .andExpect(status().isOk());
        conAdmin(put("/api/categorias/" + categoriaId), Map.of("nombre", "Bombas", "atributos", List.of(soloCaudal,
                Map.of("id", sello, "nombre", "Sello", "tipoDato", "TEXTO", "obligatorio", false))))
                .andExpect(status().isOk());

        conAdmin(get("/api/equipos/" + id))
                .andExpect(jsonPath("$.atributos[0].valor").value(15))
                .andExpect(jsonPath("$.atributos[1].valor").value("Mecánico"));
    }

    // --- Listar ---

    @Test
    void listarDevuelveLosEquiposActivosDeLaSedeOrdenadosPorCodigo() throws Exception {
        crear(planta, compresor("C-3"));
        crear(planta, compresor("A-1"));
        crear(planta, compresor("B-2"));
        crear(deposito, compresor("A-0"));
        String deBaja = crear(planta, compresor("A-9"));
        conAdmin(delete("/api/equipos/" + deBaja)).andExpect(status().isNoContent());

        JsonNode pagina = leer(conAdmin(get(rutaEquipos(planta))).andExpect(status().isOk()));
        assertThat(codigos(pagina)).containsExactly("A-1", "B-2", "C-3");
        assertThat(campos(pagina)).isEqualTo(Set.of("contenido", "pagina", "tamano", "totalElementos",
                "totalPaginas"));
        assertThat(campos(pagina.get("contenido").get(0))).isEqualTo(FORMA_EQUIPO);
        assertThat(codigos(leer(conAdmin(get(rutaEquipos(planta)).param("activo", "false")))))
                .containsExactly("A-9");
        JsonNode segunda = leer(conAdmin(get(rutaEquipos(planta)).param("pagina", "1").param("tamano", "2")));
        assertThat(codigos(segunda)).containsExactly("C-3");
        assertThat(segunda.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(segunda.get("totalPaginas").asInt()).isEqualTo(2);
    }

    @Test
    void listarFiltraPorTextoEnCodigoYNombreYPorCategoria() throws Exception {
        crear(planta, equipo("COMP-1", "Compresor", MAQUINARIA, valores(HOROMETRO, 1)));
        crear(planta, equipo("GEN-1", "Generador de compresión", MAQUINARIA, valores(HOROMETRO, 1)));
        crear(planta, equipo("SPL-1", "Split", CLIMATIZACION, valores(FRIGORIAS, 1)));
        crear(planta, equipo("X_1", "Otro", MAQUINARIA, valores(HOROMETRO, 1)));

        assertThat(codigos(leer(conAdmin(get(rutaEquipos(planta)).param("texto", " compr")))))
                .containsExactly("COMP-1", "GEN-1");
        assertThat(codigos(leer(conAdmin(get(rutaEquipos(planta)).param("texto", "spl")))))
                .containsExactly("SPL-1");
        assertThat(codigos(leer(conAdmin(get(rutaEquipos(planta)).param("texto", "_")))))
                .containsExactly("X_1");
        assertThat(codigos(leer(conAdmin(get(rutaEquipos(planta)).param("categoriaId", CLIMATIZACION)))))
                .containsExactly("SPL-1");
        assertThat(codigos(leer(conAdmin(get(rutaEquipos(planta)).param("categoriaId", MAQUINARIA)
                .param("texto", "gen"))))).containsExactly("GEN-1");
    }

    @Test
    void listarConParametrosInvalidosDa400() throws Exception {
        esError(conAdmin(get(rutaEquipos(planta)).param("tamano", "101")), 400, "VALIDACION",
                "El tamaño de página debe estar entre 1 y 100.");
        esError(conAdmin(get(rutaEquipos(planta)).param("categoriaId", "abc")), 400, "VALIDACION",
                "El valor no es válido.");
    }

    // --- Dar de baja ---

    /**
     * Baja lógica: 204 también si ya estaba de baja. CA (parte que existe hoy, el historial es CU-09): un equipo dado
     * de baja se sigue consultando.
     */
    @Test
    void darDeBajaDa204AunqueYaEstuvieraDeBajaYElEquipoSeSigueConsultando() throws Exception {
        String id = crear(planta, compresor("COMP-014"));

        conAdmin(delete("/api/equipos/" + id)).andExpect(status().isNoContent());
        conAdmin(delete("/api/equipos/" + id)).andExpect(status().isNoContent());

        conAdmin(get("/api/equipos/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.codigo").value("COMP-014"))
                .andExpect(jsonPath("$.atributos[0].valor").value(4520.5));
        assertThat(cantidadEquipos()).isEqualTo(1);
    }

    // --- S3: equipos en las categorías (CU-13) ---

    /** S3: cantidadEquipos cuenta los equipos activos de la categoría (los dados de baja no). */
    @Test
    void cantidadEquiposDeLaCategoriaCuentaSoloLosActivos() throws Exception {
        String categoriaId = crearCategoria("Bombas", List.of()).get("id").asString();
        crear(planta, equipo("B-1", "Bomba", categoriaId, null));
        crear(deposito, equipo("B-2", "Bomba", categoriaId, null));
        String deBaja = crear(planta, equipo("B-3", "Bomba", categoriaId, null));
        conAdmin(delete("/api/equipos/" + deBaja)).andExpect(status().isNoContent());

        JsonNode lista = leer(conAdmin(get("/api/categorias").param("texto", "Bombas")));
        assertThat(lista.get("contenido").get(0).get("cantidadEquipos").asLong()).isEqualTo(2);
    }

    /**
     * R4-001: en una página con varias categorías, cada una trae sus equipos activos (la consulta agrupada de la página
     * da el mismo resultado que contar una por una), y una sin equipos trae 0.
     */
    @Test
    void cantidadEquiposEnUnaPaginaConVariasCategorias() throws Exception {
        String bombas = crearCategoria("Bombas", List.of()).get("id").asString();
        crearCategoria("Motores", List.of());
        String valvulas = crearCategoria("Válvulas", List.of()).get("id").asString();
        crear(planta, equipo("B-1", "Bomba", bombas, null));
        crear(deposito, equipo("B-2", "Bomba", bombas, null));
        crear(planta, equipo("V-1", "Válvula", valvulas, null));
        String deBaja = crear(planta, equipo("V-2", "Válvula", valvulas, null));
        conAdmin(delete("/api/equipos/" + deBaja)).andExpect(status().isNoContent());
        crear(planta, compresor("C-1"));

        Map<String, Long> cantidades = new HashMap<>();
        leer(conAdmin(get("/api/categorias")).andExpect(status().isOk())).get("contenido").forEach(
                c -> cantidades.put(c.get("nombre").asString(), c.get("cantidadEquipos").asLong()));
        assertThat(cantidades).containsEntry("Bombas", 2L).containsEntry("Motores", 0L)
                .containsEntry("Válvulas", 1L).containsEntry("Maquinaria pesada", 1L)
                .containsEntry("Climatización", 0L);
    }

    /**
     * S3: no se da de baja una categoría con equipos activos (409 CATEGORIA_CON_EQUIPOS, CU-13) y sigue activa; con sus
     * equipos dados de baja, sí.
     */
    @Test
    void categoriaConEquiposActivosNoSeDaDeBajaHastaQueSeDanDeBajaSusEquipos() throws Exception {
        String categoriaId = crearCategoria("Bombas", List.of()).get("id").asString();
        String id = crear(planta, equipo("B-1", "Bomba", categoriaId, null));

        esConflicto(conAdmin(delete("/api/categorias/" + categoriaId)), "CATEGORIA_CON_EQUIPOS",
                "No se puede dar de baja: la categoría tiene equipos activos.");
        conAdmin(get("/api/categorias/" + categoriaId)).andExpect(jsonPath("$.activo").value(true));

        conAdmin(delete("/api/equipos/" + id)).andExpect(status().isNoContent());
        conAdmin(delete("/api/categorias/" + categoriaId)).andExpect(status().isNoContent());
        conAdmin(get("/api/categorias/" + categoriaId)).andExpect(jsonPath("$.activo").value(false));
    }

    // --- 401 y 403 ---

    /** CA: un técnico con sesión recibe 403 SIN_PERMISO en cualquier ruta de equipos. */
    @Test
    void tecnicoConSesionRecibe403EnCualquierRutaYNoCambiaNada() throws Exception {
        String id = crear(planta, compresor("COMP-014"));
        Map<String, Object> antes = fila(id);
        String token = tokenDe("ana@empresa.com");
        String cuerpo = json.writeValueAsString(compresor("COMP-099"));
        for (MockHttpServletRequestBuilder pedido : List.of(get(rutaEquipos(planta)),
                post(rutaEquipos(planta)).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                get("/api/equipos/" + id),
                put("/api/equipos/" + id).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                delete("/api/equipos/" + id))) {
            esError(mvc.perform(pedido.header("Authorization", "Bearer " + token)), 403, "SIN_PERMISO",
                    "No tienes permiso para esta acción.");
        }
        assertThat(cantidadEquipos()).isEqualTo(1);
        assertThat(fila(id)).isEqualTo(antes);
    }

    @Test
    void sinTokenDa401() throws Exception {
        esError(mvc.perform(get(rutaEquipos(planta))), 401, "NO_AUTENTICADO", "Tu sesión no es válida o venció.");
        esError(mvc.perform(post(rutaEquipos(planta)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(compresor("C-1")))), 401, "NO_AUTENTICADO",
                "Tu sesión no es válida o venció.");
        assertThat(cantidadEquipos()).isZero();
    }
}
