package com.fieldflow.ordenes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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
 * Criterios de aceptación de backend de CU-08 (issue #8), marcados con {@code CA:}: GET /api/ordenes (orden, filtros,
 * validaciones y paginación) y GET /api/ordenes/{ordenId} (S1), con la evidencia que todavía no existe vacía (S2), el
 * historial del equipo (S3) y la misma forma que la respuesta de POST /api/ordenes (S4). Las OT se crean por la API
 * (CU-06) y se ajustan por SQL (fecha, estado, finalización), porque todavía no hay transiciones de estado.
 * <p>
 * Usa el reloj fijo de {@link OrdenIntegrationTest} (hoy = 2026-03-14 en Buenos Aires) y el mismo contexto de Spring.
 */
@Import({ TestcontainersConfiguration.class, OrdenIntegrationTest.RelojFijo.class })
@SpringBootTest
@AutoConfigureMockMvc
class OrdenConsultaIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String RUTA = "/api/ordenes";
    private static final Instant INICIO = Instant.parse("2026-03-14T15:30:00Z");

    private static final String MAQUINARIA = "0c13a000-0000-4000-8000-000000000001";
    private static final String EJEMPLOS = "'" + MAQUINARIA + "', '0c13a000-0000-4000-8000-000000000002'";
    private static final String HOROMETRO = "0c13b000-0000-4000-8000-000000000101";
    private static final String COMBUSTIBLE = "0c13b000-0000-4000-8000-000000000102";
    /** "Mantenimiento preventivo 250 h" (Maquinaria pesada, 1 / 1, 4 ítems). */
    private static final String PREVENTIVO_250 = "0c14a000-0000-4000-8000-000000000001";
    private static final String TIPOS_EJEMPLO = "'0c14a000-0000-4000-8000-000000000001', "
            + "'0c14a000-0000-4000-8000-000000000002', '0c14a000-0000-4000-8000-000000000003'";

    private static final Set<String> FORMA_FILA = Set.of("id", "numero", "estado", "fechaProgramada", "cliente", "sede",
            "equipo", "tipoServicio", "tecnico");
    private static final Set<String> FORMA_PAGINA = Set.of("contenido", "pagina", "tamano", "totalElementos",
            "totalPaginas");
    private static final Set<String> FORMA_REFERENCIA = Set.of("id", "nombre");
    private static final Set<String> FORMA_EQUIPO_FILA = Set.of("id", "codigo", "nombre");
    private static final Set<String> FORMA_OT = Set.of("id", "numero", "estado", "fechaProgramada", "instrucciones",
            "creadaEn", "iniciadaEn", "finalizadaEn", "fotosAntesMinimas", "fotosDespuesMinimas", "version",
            "confirmacionEquipo", "cliente", "sede", "equipo", "tipoServicio", "tecnico", "creadaPor", "checklist",
            "fotos", "notasVoz", "observaciones", "conformidad", "eventos", "historialEquipo");
    private static final Set<String> FORMA_HISTORIAL = Set.of("id", "numero", "tipoServicio", "finalizadaEn",
            "observaciones");

    private static final String MSJ_ESTADO = "El estado no es válido.";
    private static final String MSJ_TECNICO = "El técnico no es válido.";
    private static final String MSJ_EQUIPO = "El equipo no es válido.";
    private static final String MSJ_DESDE = "La fecha 'desde' no es válida.";
    private static final String MSJ_HASTA = "La fecha 'hasta' no es válida.";
    private static final String MSJ_HASTA_ANTERIOR = "La fecha 'hasta' no puede ser anterior a 'desde'.";
    private static final String MSJ_TAMANO = "El tamaño debe estar entre 1 y 100.";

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
    @Autowired
    OrdenIntegrationTest.RelojDePrueba reloj;

    private final ObjectMapper json = new ObjectMapper();

    private String tokenAdmin;
    private Usuario admin;
    private Usuario ana;
    private Usuario carlos;
    private Cliente frigorifico;
    private Sede planta;
    private String compresor;
    private String generador;

    @BeforeEach
    void cargarDatos() throws Exception {
        reloj.fijar(INICIO);
        borrarDatos();
        usuarios.deleteAll();
        admin = usuarios.save(new Usuario("Luis Gómez", "luis@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.ADMIN));
        ana = usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.TECNICO));
        carlos = usuarios.save(new Usuario("Carlos Ruiz", "carlos@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.TECNICO));
        frigorifico = clientes.save(new Cliente("Frigorífico Sur", null, null));
        planta = sedes.save(new Sede(frigorifico.getId(), "Planta Quilmes", "Av. Calchaquí 1200, Quilmes",
                "Marcos Díaz", "+54 11 4444-1111"));
        tokenAdmin = tokenDe("luis@empresa.com");
        compresor = crearEquipo("COMP-014", "Compresor de tornillo");
        generador = crearEquipo("GEN-002", "Generador");
    }

    @AfterEach
    void limpiar() {
        borrarDatos();
    }

    private void borrarDatos() {
        jdbc.update("delete from eventos_orden");
        jdbc.update("delete from items_orden");
        jdbc.update("delete from ordenes_trabajo");
        jdbc.update("delete from equipos");
        jdbc.update("delete from sedes");
        jdbc.update("delete from clientes");
        jdbc.update("delete from tipos_servicio where id not in (" + TIPOS_EJEMPLO + ")");
        jdbc.update("delete from atributos_categoria where categoria_id not in (" + EJEMPLOS + ")");
        jdbc.update("delete from categorias where id not in (" + EJEMPLOS + ")");
    }

    private String tokenDe(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asString();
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

    private static Set<String> campos(JsonNode nodo) {
        return Set.copyOf(nodo.propertyNames());
    }

    private Map<String, Object> equipo(String codigo, String nombre, double horometro) {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put(HOROMETRO, horometro);
        atributos.put(COMBUSTIBLE, "Diésel");
        Map<String, Object> e = new HashMap<>();
        e.put("codigo", codigo);
        e.put("nombre", nombre);
        e.put("categoriaId", MAQUINARIA);
        e.put("marca", "Atlas");
        e.put("modelo", "GA-30");
        e.put("numeroSerie", "AI123456");
        e.put("atributos", atributos);
        return e;
    }

    private String crearEquipo(String codigo, String nombre) throws Exception {
        return leer(conAdmin(post("/api/sedes/" + planta.getId() + "/equipos"), equipo(codigo, nombre, 4520.5))
                .andExpect(status().isCreated())).get("id").asString();
    }

    /** Crea una OT por la API (CU-06) y devuelve su cuerpo 201. */
    private JsonNode crearOt(String equipoId, Usuario tecnico) throws Exception {
        Map<String, Object> o = new HashMap<>();
        o.put("equipoId", equipoId);
        o.put("tipoServicioId", PREVENTIVO_250);
        o.put("fechaProgramada", LocalDate.now(reloj).toString());
        o.put("instrucciones", "Llevar filtro de aire de repuesto.");
        o.put("tecnicoId", tecnico == null ? null : tecnico.getId().toString());
        return leer(conAdmin(post(RUTA), o).andExpect(status().isCreated()));
    }

    /** Crea una OT y le fija la fecha programada por SQL; devuelve su id. */
    private String ot(String equipoId, Usuario tecnico, String fecha) throws Exception {
        String id = crearOt(equipoId, tecnico).get("id").asString();
        jdbc.update("update ordenes_trabajo set fecha_programada = ? where id = ?", LocalDate.parse(fecha),
                UUID.fromString(id));
        return id;
    }

    /** Pasa la OT a FINALIZADA por SQL (todavía no hay transiciones), con su hora de finalización. */
    private void finalizar(String id, String finalizadaEn) {
        jdbc.update("update ordenes_trabajo set estado = 'FINALIZADA', finalizada_en = ? where id = ?",
                Timestamp.from(Instant.parse(finalizadaEn)), UUID.fromString(id));
    }

    private void enEjecucion(String id) {
        jdbc.update("update ordenes_trabajo set estado = 'EN_EJECUCION' where id = ?", UUID.fromString(id));
    }

    private List<String> ids(JsonNode pagina) {
        List<String> ids = new ArrayList<>();
        pagina.get("contenido").forEach(f -> ids.add(f.get("id").asString()));
        return ids;
    }

    private JsonNode listar(MockHttpServletRequestBuilder pedido) throws Exception {
        return leer(conAdmin(pedido).andExpect(status().isOk()));
    }

    /** 400 VALIDACION con un solo campo y su mensaje. */
    private void esValidacion(MockHttpServletRequestBuilder pedido, String campo, String mensaje) throws Exception {
        ResultActions r = conAdmin(pedido);
        r.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value(mensaje));
        JsonNode respuesta = leer(r);
        assertThat(campos(respuesta.get("campos"))).containsExactly(campo);
        assertThat(respuesta.get("campos").get(campo).asString()).isEqualTo(mensaje);
    }

    private static void esError(ResultActions r, int status, String codigo, String mensaje) throws Exception {
        r.andExpect(status().is(status))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.mensaje").value(mensaje));
    }

    // --- Listar ---

    /**
     * CA: con OT existentes, 200 con contenido ordenado por fecha programada descendente (y número descendente si
     * coincide), con número, cliente, sede, equipo, tipo de servicio, técnico, fecha y estado en cada fila.
     */
    @Test
    void listarOrdenaPorFechaDescendenteYNumeroDescendenteConLaFormaDelIssue() throws Exception {
        String vieja = ot(compresor, ana, "2026-03-10");
        String mismaFechaPrimera = ot(compresor, null, "2026-03-20");
        String mismaFechaSegunda = ot(generador, carlos, "2026-03-20");
        String media = ot(generador, ana, "2026-03-15");

        JsonNode pagina = listar(get(RUTA));

        assertThat(campos(pagina)).isEqualTo(FORMA_PAGINA);
        assertThat(ids(pagina)).containsExactly(mismaFechaSegunda, mismaFechaPrimera, media, vieja);
        assertThat(pagina.get("pagina").asInt()).isZero();
        assertThat(pagina.get("tamano").asInt()).isEqualTo(20);
        assertThat(pagina.get("totalElementos").asLong()).isEqualTo(4);
        assertThat(pagina.get("totalPaginas").asInt()).isEqualTo(1);

        JsonNode fila = pagina.get("contenido").get(0);
        assertThat(campos(fila)).isEqualTo(FORMA_FILA);
        assertThat(fila.get("numero").asLong()).isPositive();
        assertThat(fila.get("estado").asString()).isEqualTo("ASIGNADA");
        assertThat(fila.get("fechaProgramada").asString()).isEqualTo("2026-03-20");
        assertThat(campos(fila.get("cliente"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(fila.get("cliente").get("id").asString()).isEqualTo(frigorifico.getId().toString());
        assertThat(fila.get("cliente").get("nombre").asString()).isEqualTo("Frigorífico Sur");
        assertThat(campos(fila.get("sede"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(fila.get("sede").get("id").asString()).isEqualTo(planta.getId().toString());
        assertThat(fila.get("sede").get("nombre").asString()).isEqualTo("Planta Quilmes");
        assertThat(campos(fila.get("equipo"))).isEqualTo(FORMA_EQUIPO_FILA);
        assertThat(fila.get("equipo").get("id").asString()).isEqualTo(generador);
        assertThat(fila.get("equipo").get("codigo").asString()).isEqualTo("GEN-002");
        assertThat(fila.get("equipo").get("nombre").asString()).isEqualTo("Generador");
        assertThat(campos(fila.get("tipoServicio"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(fila.get("tipoServicio").get("id").asString()).isEqualTo(PREVENTIVO_250);
        assertThat(fila.get("tipoServicio").get("nombre").asString()).isEqualTo("Mantenimiento preventivo 250 h");
        assertThat(campos(fila.get("tecnico"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(fila.get("tecnico").get("id").asString()).isEqualTo(carlos.getId().toString());
        assertThat(fila.get("tecnico").get("nombre").asString()).isEqualTo("Carlos Ruiz");

        JsonNode sinTecnico = pagina.get("contenido").get(1);
        assertThat(sinTecnico.get("estado").asString()).isEqualTo("PENDIENTE");
        assertThat(sinTecnico.get("tecnico").isNull()).isTrue();
        assertThat(sinTecnico.get("numero").asLong()).isLessThan(fila.get("numero").asLong());
    }

    /** CA: estado=FINALIZADA → solo OT finalizadas. */
    @Test
    void filtroEstadoFinalizadaDevuelveSoloFinalizadas() throws Exception {
        String finalizada = ot(compresor, ana, "2026-03-10");
        finalizar(finalizada, "2026-03-10T14:00:00Z");
        String enEjecucion = ot(compresor, ana, "2026-03-11");
        enEjecucion(enEjecucion);
        ot(generador, null, "2026-03-12");
        ot(generador, carlos, "2026-03-13");

        JsonNode pagina = listar(get(RUTA).param("estado", "FINALIZADA"));
        assertThat(ids(pagina)).containsExactly(finalizada);
        assertThat(pagina.get("contenido").get(0).get("estado").asString()).isEqualTo("FINALIZADA");
        assertThat(ids(listar(get(RUTA).param("estado", "EN_EJECUCION")))).containsExactly(enEjecucion);
        assertThat(pagina.get("totalElementos").asLong()).isEqualTo(1);
    }

    /** Cada filtro por separado: técnico, equipo, desde y hasta (inclusive). */
    @Test
    void cadaFiltroPorSeparado() throws Exception {
        String a = ot(compresor, ana, "2026-03-10");
        String b = ot(compresor, carlos, "2026-03-15");
        String c = ot(generador, ana, "2026-03-20");
        String d = ot(generador, null, "2026-03-25");

        assertThat(ids(listar(get(RUTA).param("tecnicoId", ana.getId().toString())))).containsExactly(c, a);
        assertThat(ids(listar(get(RUTA).param("equipoId", generador)))).containsExactly(d, c);
        assertThat(ids(listar(get(RUTA).param("desde", "2026-03-15")))).containsExactly(d, c, b);
        assertThat(ids(listar(get(RUTA).param("hasta", "2026-03-15")))).containsExactly(b, a);
        assertThat(ids(listar(get(RUTA).param("desde", "2026-03-20").param("hasta", "2026-03-20"))))
                .containsExactly(c);
    }

    /** CA: varios filtros a la vez → solo las OT que cumplen todos. */
    @Test
    void variosFiltrosSeCombinanConY() throws Exception {
        String buscada = ot(compresor, ana, "2026-03-15");
        finalizar(buscada, "2026-03-15T14:00:00Z");
        String otraFecha = ot(compresor, ana, "2026-04-15");
        finalizar(otraFecha, "2026-04-15T14:00:00Z");
        String otroTecnico = ot(compresor, carlos, "2026-03-16");
        finalizar(otroTecnico, "2026-03-16T14:00:00Z");
        String otroEquipo = ot(generador, ana, "2026-03-17");
        finalizar(otroEquipo, "2026-03-17T14:00:00Z");
        ot(compresor, ana, "2026-03-18");

        JsonNode pagina = listar(get(RUTA).param("estado", "FINALIZADA").param("tecnicoId", ana.getId().toString())
                .param("equipoId", compresor).param("desde", "2026-03-01").param("hasta", "2026-03-31"));
        assertThat(ids(pagina)).containsExactly(buscada);
        assertThat(pagina.get("totalElementos").asLong()).isEqualTo(1);
    }

    /** CA: filtros sin coincidencias → 200 con contenido [] y total 0. */
    @Test
    void sinCoincidenciasDa200ConContenidoVacio() throws Exception {
        ot(compresor, ana, "2026-03-15");
        JsonNode pagina = listar(get(RUTA).param("tecnicoId", carlos.getId().toString()));
        assertThat(pagina.get("contenido").isArray()).isTrue();
        assertThat(pagina.get("contenido").size()).isZero();
        assertThat(pagina.get("totalElementos").asLong()).isZero();
        assertThat(pagina.get("totalPaginas").asInt()).isZero();
        assertThat(listar(get(RUTA).param("equipoId", UUID.randomUUID().toString())).get("totalElementos")
                .asLong()).isZero();
    }

    @Test
    void sinOtDa200ConContenidoVacio() throws Exception {
        JsonNode pagina = listar(get(RUTA));
        assertThat(pagina.get("contenido").size()).isZero();
        assertThat(pagina.get("totalElementos").asLong()).isZero();
    }

    @Test
    void paginaYTamanoRecortanElResultado() throws Exception {
        String a = ot(compresor, ana, "2026-03-10");
        ot(compresor, ana, "2026-03-11");
        ot(compresor, ana, "2026-03-12");
        JsonNode pagina = listar(get(RUTA).param("pagina", "1").param("tamano", "2"));
        assertThat(ids(pagina)).containsExactly(a);
        assertThat(pagina.get("pagina").asInt()).isEqualTo(1);
        assertThat(pagina.get("tamano").asInt()).isEqualTo(2);
        assertThat(pagina.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(pagina.get("totalPaginas").asInt()).isEqualTo(2);
    }

    /** Filtros en blanco (como los manda un formulario vacío) no filtran. */
    @Test
    void filtrosEnBlancoNoFiltran() throws Exception {
        ot(compresor, ana, "2026-03-10");
        JsonNode pagina = listar(get(RUTA).param("estado", "").param("tecnicoId", "").param("equipoId", "")
                .param("desde", "").param("hasta", ""));
        assertThat(pagina.get("totalElementos").asLong()).isEqualTo(1);
    }

    /** CA: estado=CANCELADA → 400 con campos indicando estado y "El estado no es válido.". */
    @Test
    void estadoCanceladaDa400EnEstado() throws Exception {
        esValidacion(get(RUTA).param("estado", "CANCELADA"), "estado", MSJ_ESTADO);
        esValidacion(get(RUTA).param("estado", "finalizada"), "estado", MSJ_ESTADO);
    }

    @Test
    void tecnicoIdYEquipoIdQueNoSonUuidDan400ConSuMensaje() throws Exception {
        esValidacion(get(RUTA).param("tecnicoId", "abc"), "tecnicoId", MSJ_TECNICO);
        esValidacion(get(RUTA).param("equipoId", "abc"), "equipoId", MSJ_EQUIPO);
    }

    @Test
    void fechasInvalidasDan400ConSuMensaje() throws Exception {
        esValidacion(get(RUTA).param("desde", "2026-02-30"), "desde", MSJ_DESDE);
        esValidacion(get(RUTA).param("desde", "14/03/2026"), "desde", MSJ_DESDE);
        esValidacion(get(RUTA).param("hasta", "2026-13-01"), "hasta", MSJ_HASTA);
        esValidacion(get(RUTA).param("hasta", "mañana"), "hasta", MSJ_HASTA);
    }

    /** CA: desde posterior a hasta → 400 con "La fecha 'hasta' no puede ser anterior a 'desde'.". */
    @Test
    void desdePosteriorAHastaDa400EnHasta() throws Exception {
        esValidacion(get(RUTA).param("desde", "2026-03-20").param("hasta", "2026-03-19"), "hasta",
                MSJ_HASTA_ANTERIOR);
    }

    /** CA: tamano=500 → 400 con "El tamaño debe estar entre 1 y 100.". */
    @Test
    void tamanoFueraDeRangoDa400() throws Exception {
        esValidacion(get(RUTA).param("tamano", "500"), "tamano", MSJ_TAMANO);
        esValidacion(get(RUTA).param("tamano", "0"), "tamano", MSJ_TAMANO);
        listar(get(RUTA).param("tamano", "100"));
        listar(get(RUTA).param("tamano", "1"));
    }

    @Test
    void paginaNegativaOFueraDeRangoDa400EnPagina() throws Exception {
        esValidacion(get(RUTA).param("pagina", "-1"), "pagina", "La página no puede ser negativa.");
        esValidacion(get(RUTA).param("pagina", "2000000000").param("tamano", "100"), "pagina",
                "La página está fuera de rango.");
    }

    // --- Detalle ---

    /**
     * CA: una OT Asignada sin ejecutar → 200 con los datos generales; S2: fotos y notasVoz [], observaciones,
     * conformidad y confirmacionEquipo null, y el checklist sin respuestas.
     */
    @Test
    void detalleDeUnaOtSinEjecutarTraeDatosGeneralesYEvidenciaVacia() throws Exception {
        JsonNode creada = crearOt(compresor, ana);
        String id = creada.get("id").asString();

        JsonNode ot = leer(conAdmin(get(RUTA + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ASIGNADA"))
                .andExpect(jsonPath("$.instrucciones").value("Llevar filtro de aire de repuesto."))
                .andExpect(jsonPath("$.cliente.nombre").value("Frigorífico Sur"))
                .andExpect(jsonPath("$.sede.nombre").value("Planta Quilmes"))
                .andExpect(jsonPath("$.sede.direccion").value("Av. Calchaquí 1200, Quilmes"))
                .andExpect(jsonPath("$.sede.contactoNombre").value("Marcos Díaz"))
                .andExpect(jsonPath("$.sede.contactoTelefono").value("+54 11 4444-1111"))
                .andExpect(jsonPath("$.equipo.codigo").value("COMP-014"))
                .andExpect(jsonPath("$.equipo.categoria.id").value(MAQUINARIA))
                .andExpect(jsonPath("$.equipo.atributos[0].atributoId").value(HOROMETRO))
                .andExpect(jsonPath("$.equipo.atributos[0].valor").value(4520.5))
                .andExpect(jsonPath("$.tipoServicio.id").value(PREVENTIVO_250))
                .andExpect(jsonPath("$.tecnico.id").value(ana.getId().toString()))
                .andExpect(jsonPath("$.tecnico.nombre").value("Ana Pérez"))
                .andExpect(jsonPath("$.creadaPor.id").value(admin.getId().toString()))
                .andExpect(jsonPath("$.creadaPor.nombre").value("Luis Gómez"))
                .andExpect(jsonPath("$.fotosAntesMinimas").value(1))
                .andExpect(jsonPath("$.fotosDespuesMinimas").value(1))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.checklist.length()").value(4))
                .andExpect(jsonPath("$.eventos.length()").value(1))
                .andExpect(jsonPath("$.eventos[0].estadoNuevo").value("ASIGNADA")));

        assertThat(campos(ot)).isEqualTo(FORMA_OT);
        assertThat(ot.get("iniciadaEn").isNull()).isTrue();
        assertThat(ot.get("finalizadaEn").isNull()).isTrue();
        assertThat(ot.get("confirmacionEquipo").isNull()).isTrue();
        assertThat(ot.get("fotos").isArray()).isTrue();
        assertThat(ot.get("fotos").size()).isZero();
        assertThat(ot.get("notasVoz").isArray()).isTrue();
        assertThat(ot.get("notasVoz").size()).isZero();
        assertThat(ot.get("observaciones").isNull()).isTrue();
        assertThat(ot.get("conformidad").isNull()).isTrue();
        assertThat(ot.get("historialEquipo").size()).isZero();
        for (JsonNode item : ot.get("checklist")) {
            assertThat(item.get("valorSiNo").isNull()).isTrue();
            assertThat(item.get("valorOpcion").isNull()).isTrue();
            assertThat(item.get("valorNumero").isNull()).isTrue();
            assertThat(item.get("valorTexto").isNull()).isTrue();
            assertThat(item.get("respondidoEn").isNull()).isTrue();
        }
    }

    /** S4: el detalle tiene la misma forma y los mismos datos que la respuesta 201 de POST /api/ordenes. */
    @Test
    void detalleEsIgualALaRespuestaDeCrear() throws Exception {
        JsonNode creada = crearOt(compresor, ana);
        JsonNode detalle = leer(conAdmin(get(RUTA + "/" + creada.get("id").asString())).andExpect(status().isOk()));
        assertThat(detalle).isEqualTo(creada);
    }

    /** Un técnico sin asignar aparece como null en el detalle. */
    @Test
    void detalleDeUnaOtPendienteTieneTecnicoNull() throws Exception {
        String id = crearOt(compresor, null).get("id").asString();
        JsonNode ot = leer(conAdmin(get(RUTA + "/" + id)).andExpect(status().isOk()));
        assertThat(ot.get("estado").asString()).isEqualTo("PENDIENTE");
        assertThat(ot.get("tecnico").isNull()).isTrue();
    }

    /** equipo.atributos muestra los datos de la categoría con su valor actual, no el de cuando se creó la OT. */
    @Test
    void detalleMuestraElValorActualDeLosDatosDelEquipo() throws Exception {
        String id = crearOt(compresor, ana).get("id").asString();
        conAdmin(put("/api/equipos/" + compresor), equipo("COMP-014", "Compresor de tornillo", 4600.0))
                .andExpect(status().isOk());
        conAdmin(get(RUTA + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.equipo.atributos[0].atributoId").value(HOROMETRO))
                .andExpect(jsonPath("$.equipo.atributos[0].valor").value(4600.0));
    }

    /** Los eventos van del más antiguo al más reciente. */
    @Test
    void eventosVanDelMasAntiguoAlMasReciente() throws Exception {
        JsonNode creada = crearOt(compresor, ana);
        String id = creada.get("id").asString();
        Instant creadaEn = Instant.parse(creada.get("creadaEn").asString());
        Instant inicio = creadaEn.plusSeconds(3600);
        Instant fin = creadaEn.plusSeconds(7200);
        // Se insertan desordenados: primero el más reciente.
        jdbc.update("insert into eventos_orden (id, orden_id, estado_anterior, estado_nuevo, usuario_id, ocurrido_en)"
                + " values (?, ?, 'EN_EJECUCION', 'FINALIZADA', ?, ?)", UUID.randomUUID(), UUID.fromString(id),
                ana.getId(), Timestamp.from(fin));
        jdbc.update("insert into eventos_orden (id, orden_id, estado_anterior, estado_nuevo, usuario_id, ocurrido_en)"
                + " values (?, ?, 'ASIGNADA', 'EN_EJECUCION', ?, ?)", UUID.randomUUID(), UUID.fromString(id),
                ana.getId(), Timestamp.from(inicio));

        JsonNode eventos = leer(conAdmin(get(RUTA + "/" + id)).andExpect(status().isOk())).get("eventos");
        assertThat(eventos.size()).isEqualTo(3);
        assertThat(eventos.get(0).get("estadoAnterior").isNull()).isTrue();
        assertThat(eventos.get(0).get("estadoNuevo").asString()).isEqualTo("ASIGNADA");
        assertThat(eventos.get(0).get("usuario").get("nombre").asString()).isEqualTo("Luis Gómez");
        assertThat(eventos.get(1).get("estadoAnterior").asString()).isEqualTo("ASIGNADA");
        assertThat(eventos.get(1).get("estadoNuevo").asString()).isEqualTo("EN_EJECUCION");
        assertThat(eventos.get(1).get("usuario").get("id").asString()).isEqualTo(ana.getId().toString());
        assertThat(Instant.parse(eventos.get(1).get("ocurridoEn").asString())).isEqualTo(inicio);
        assertThat(eventos.get(2).get("estadoNuevo").asString()).isEqualTo("FINALIZADA");
        assertThat(Instant.parse(eventos.get(2).get("ocurridoEn").asString())).isEqualTo(fin);
    }

    /**
     * S3: historialEquipo trae las últimas 5 OT finalizadas del mismo equipo, de la más reciente a la más antigua, sin
     * la actual, sin las de otros equipos y sin las que no están finalizadas, con { id, numero, tipoServicio,
     * finalizadaEn, observaciones }.
     */
    @Test
    void historialTraeLasUltimasCincoFinalizadasDelMismoEquipoSinLaActual() throws Exception {
        List<String> finalizadas = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            String id = ot(compresor, ana, "2026-03-0" + i);
            finalizar(id, "2026-03-0" + i + "T14:00:00Z");
            finalizadas.add(id);
        }
        String deOtroEquipo = ot(generador, ana, "2026-03-09");
        finalizar(deOtroEquipo, "2026-03-09T14:00:00Z");
        String abierta = ot(compresor, ana, "2026-03-10");
        enEjecucion(abierta);
        String actual = ot(compresor, ana, "2026-03-11");
        finalizar(actual, "2026-03-11T14:00:00Z");

        JsonNode historial = leer(conAdmin(get(RUTA + "/" + actual)).andExpect(status().isOk()))
                .get("historialEquipo");

        List<String> ids = new ArrayList<>();
        historial.forEach(h -> ids.add(h.get("id").asString()));
        assertThat(ids).containsExactly(finalizadas.get(6), finalizadas.get(5), finalizadas.get(4),
                finalizadas.get(3), finalizadas.get(2));
        JsonNode primera = historial.get(0);
        assertThat(campos(primera)).isEqualTo(FORMA_HISTORIAL);
        assertThat(primera.get("numero").asLong()).isPositive();
        assertThat(primera.get("tipoServicio").asString()).isEqualTo("Mantenimiento preventivo 250 h");
        assertThat(primera.get("finalizadaEn").asString()).isEqualTo("2026-03-07T14:00:00Z");
        // La OT todavía no tiene observaciones (llegan con CU-11/CU-12): van null.
        assertThat(primera.get("observaciones").isNull()).isTrue();

        // Desde una OT abierta del mismo equipo también se ven las 5 últimas finalizadas (incluida "actual").
        JsonNode desdeAbierta = leer(conAdmin(get(RUTA + "/" + abierta)).andExpect(status().isOk()))
                .get("historialEquipo");
        assertThat(desdeAbierta.size()).isEqualTo(5);
        assertThat(desdeAbierta.get(0).get("id").asString()).isEqualTo(actual);
    }

    /** CA: ordenId inexistente → 404 ORDEN_NO_ENCONTRADA "La OT no existe.". */
    @Test
    void ordenInexistenteDa404() throws Exception {
        ResultActions r = conAdmin(get(RUTA + "/" + UUID.randomUUID()));
        esError(r, 404, "ORDEN_NO_ENCONTRADA", "La OT no existe.");
        assertThat(leer(r).get("campos").isEmpty()).isTrue();
    }

    // --- Seguridad ---

    /** CA: un técnico con sesión → 403 SIN_PERMISO en las dos rutas. */
    @Test
    void tecnicoDa403SinPermiso() throws Exception {
        String id = crearOt(compresor, ana).get("id").asString();
        String tokenTecnico = tokenDe("ana@empresa.com");
        esError(mvc.perform(get(RUTA).header("Authorization", "Bearer " + tokenTecnico)), 403, "SIN_PERMISO",
                "No tienes permiso para esta acción.");
        esError(mvc.perform(get(RUTA + "/" + id).header("Authorization", "Bearer " + tokenTecnico)), 403,
                "SIN_PERMISO", "No tienes permiso para esta acción.");
    }

    /** Sin token → 401 NO_AUTENTICADO en las dos rutas. */
    @Test
    void sinTokenDa401NoAutenticado() throws Exception {
        String id = crearOt(compresor, ana).get("id").asString();
        esError(mvc.perform(get(RUTA)), 401, "NO_AUTENTICADO", "Tu sesión no es válida o venció.");
        esError(mvc.perform(get(RUTA + "/" + id)), 401, "NO_AUTENTICADO", "Tu sesión no es válida o venció.");
    }
}
