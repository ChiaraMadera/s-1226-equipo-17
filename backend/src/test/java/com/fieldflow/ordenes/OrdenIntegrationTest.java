package com.fieldflow.ordenes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
 * Criterios de aceptación de backend de CU-06 (issue #6), marcados con {@code CA:}, más S2 (TIPO_SERVICIO_SIN_CHECKLIST),
 * S3 (número correlativo sin repetir con creaciones simultáneas), S4 (fotos, notasVoz, historialEquipo vacíos y
 * observaciones, conformidad null) y S5 (la lista de tipos de servicio que usa el formulario). Los criterios de la
 * pantalla (secciones, borrados en cascada, "Elige un equipo.", doble clic) son de T2.
 * <p>
 * Usa las categorías y los tipos de servicio de ejemplo (V5 y V7) sin cambiarlos; los tipos propios se borran al
 * terminar.
 * <p>
 * "Hoy" sale de un reloj fijo ({@link RelojDePrueba}, {@link #INICIO}) que reemplaza al {@link Clock} de la aplicación,
 * así los tests no dependen de la hora en que corren (R3-001).
 */
@Import({ TestcontainersConfiguration.class, OrdenIntegrationTest.RelojFijo.class })
@SpringBootTest
@AutoConfigureMockMvc
class OrdenIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String RUTA = "/api/ordenes";

    /** Zona en la que se decide "hoy" (la misma que usa el servidor). */
    private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");

    /** Instante del reloj fijo al empezar cada test: 12:30 del 2026-03-14 en Buenos Aires. */
    private static final Instant INICIO = Instant.parse("2026-03-14T15:30:00Z");

    /** Reloj que se puede mover a mano, en la zona de la aplicación. */
    static final class RelojDePrueba extends Clock {

        private final ZoneId zona;
        private volatile Instant ahora;

        RelojDePrueba(ZoneId zona, Instant ahora) {
            this.zona = zona;
            this.ahora = ahora;
        }

        void fijar(Instant instante) {
            this.ahora = instante;
        }

        @Override
        public ZoneId getZone() {
            return zona;
        }

        @Override
        public Clock withZone(ZoneId otraZona) {
            return new RelojDePrueba(otraZona, ahora);
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        RelojDePrueba relojDePrueba() {
            return new RelojDePrueba(ZONA, INICIO);
        }
    }

    private static final String MAQUINARIA = "0c13a000-0000-4000-8000-000000000001";
    private static final String CLIMATIZACION = "0c13a000-0000-4000-8000-000000000002";
    private static final String EJEMPLOS = "'" + MAQUINARIA + "', '" + CLIMATIZACION + "'";
    private static final String HOROMETRO = "0c13b000-0000-4000-8000-000000000101";
    private static final String COMBUSTIBLE = "0c13b000-0000-4000-8000-000000000102";

    /** "Mantenimiento preventivo 250 h" (Maquinaria pesada, 1 / 1, 4 ítems). */
    private static final String PREVENTIVO_250 = "0c14a000-0000-4000-8000-000000000001";
    /** "Mantenimiento preventivo" de Climatización. */
    private static final String PREVENTIVO_CLIMA = "0c14a000-0000-4000-8000-000000000003";
    private static final String TIPOS_EJEMPLO = "'0c14a000-0000-4000-8000-000000000001', "
            + "'0c14a000-0000-4000-8000-000000000002', '0c14a000-0000-4000-8000-000000000003'";

    private static final Set<String> FORMA_OT = Set.of("id", "numero", "estado", "fechaProgramada", "instrucciones",
            "creadaEn", "iniciadaEn", "finalizadaEn", "fotosAntesMinimas", "fotosDespuesMinimas", "version",
            "confirmacionEquipo", "cliente",
            "sede", "equipo", "tipoServicio", "tecnico", "creadaPor", "checklist", "fotos", "notasVoz", "observaciones",
            "conformidad", "eventos", "historialEquipo");
    private static final Set<String> FORMA_ITEM = Set.of("id", "posicion", "texto", "tipoRespuesta", "opciones",
            "unidad", "obligatorio", "valorSiNo", "valorOpcion", "valorNumero", "valorTexto", "respondidoEn");
    private static final Set<String> FORMA_SEDE = Set.of("id", "nombre", "direccion", "contactoNombre",
            "contactoTelefono");
    private static final Set<String> FORMA_EQUIPO = Set.of("id", "codigo", "nombre", "marca", "modelo",
            "numeroSerie", "categoria", "atributos");
    private static final Set<String> FORMA_EVENTO = Set.of("estadoAnterior", "estadoNuevo", "usuario", "ocurridoEn");
    private static final Set<String> FORMA_REFERENCIA = Set.of("id", "nombre");

    private static final String MSJ_EQUIPO = "El equipo es obligatorio.";
    private static final String MSJ_TIPO = "El tipo de servicio es obligatorio.";
    private static final String MSJ_FECHA = "La fecha es obligatoria.";
    private static final String MSJ_FECHA_INVALIDA = "La fecha no es válida.";
    private static final String MSJ_FECHA_PASADA = "La fecha no puede ser anterior a hoy.";
    private static final String MSJ_INSTRUCCIONES = "Las instrucciones no pueden superar 2000 caracteres.";
    private static final String MSJ_TECNICO = "El técnico no es válido.";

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
    RelojDePrueba reloj;

    private final ObjectMapper json = new ObjectMapper();

    private String tokenAdmin;
    private Usuario admin;
    private Usuario ana;
    private Usuario tecnicoDeBaja;
    private Cliente frigorifico;
    private Sede planta;
    private String compresor;

    @BeforeEach
    void cargarDatos() throws Exception {
        reloj.fijar(INICIO);
        borrarDatos();
        usuarios.deleteAll();
        admin = usuarios.save(new Usuario("Luis Gómez", "luis@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.ADMIN));
        ana = usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.TECNICO));
        Usuario baja = new Usuario("Beto Baja", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO);
        baja.darDeBaja();
        tecnicoDeBaja = usuarios.save(baja);
        frigorifico = clientes.save(new Cliente("Frigorífico Sur", null, null));
        planta = sedes.save(new Sede(frigorifico.getId(), "Planta Quilmes", "Av. Calchaquí 1200, Quilmes",
                "Marcos Díaz", "+54 11 4444-1111"));
        tokenAdmin = tokenDe("luis@empresa.com");
        compresor = crearEquipo(planta, "COMP-014");
    }

    @AfterEach
    void limpiar() {
        borrarDatos();
    }

    /** OT, equipos, sedes, clientes y los tipos de servicio y categorías que no son de ejemplo. */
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

    // --- Pedidos ---

    /** El día de hoy según el reloj fijo. */
    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    private Map<String, Object> orden(String equipoId, String tipoServicioId, Object fecha, String tecnicoId) {
        Map<String, Object> o = new HashMap<>();
        o.put("equipoId", equipoId);
        o.put("tipoServicioId", tipoServicioId);
        o.put("fechaProgramada", fecha);
        o.put("instrucciones", "Llevar filtro de aire de repuesto.");
        o.put("tecnicoId", tecnicoId);
        return o;
    }

    /** Pedido válido: el compresor, el preventivo de 250 h, hoy y Ana. */
    private Map<String, Object> ordenValida() {
        return orden(compresor, PREVENTIVO_250, hoy().toString(), ana.getId().toString());
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin));
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido, Object cuerpo) throws Exception {
        return conAdmin(pedido.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private ResultActions crearOt(Object cuerpo) throws Exception {
        return conAdmin(post(RUTA), cuerpo);
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String crearEquipo(Sede sede, String codigo) throws Exception {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put(HOROMETRO, 4520.5);
        atributos.put(COMBUSTIBLE, "Diésel");
        Map<String, Object> e = new HashMap<>();
        e.put("codigo", codigo);
        e.put("nombre", "Compresor de tornillo");
        e.put("categoriaId", MAQUINARIA);
        e.put("marca", "Atlas");
        e.put("modelo", "GA-30");
        e.put("numeroSerie", "AI123456");
        e.put("atributos", atributos);
        return leer(conAdmin(post("/api/sedes/" + sede.getId() + "/equipos"), e).andExpect(status().isCreated()))
                .get("id").asString();
    }

    private static Map<String, Object> item(String texto) {
        Map<String, Object> i = new HashMap<>();
        i.put("texto", texto);
        i.put("tipoRespuesta", "SI_NO");
        i.put("obligatorio", true);
        return i;
    }

    private static Map<String, Object> tipo(String nombre, int fotosAntes, int fotosDespues, List<?> items) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("categoriaId", MAQUINARIA);
        t.put("nombre", nombre);
        t.put("fotosAntesMinimas", fotosAntes);
        t.put("fotosDespuesMinimas", fotosDespues);
        t.put("items", items);
        return t;
    }

    private String crearTipo(String nombre, int fotosAntes, int fotosDespues, List<?> items) throws Exception {
        return leer(conAdmin(post("/api/tipos-servicio"), tipo(nombre, fotosAntes, fotosDespues, items))
                .andExpect(status().isCreated())).get("id").asString();
    }

    private static Set<String> campos(JsonNode nodo) {
        return Set.copyOf(nodo.propertyNames());
    }

    private long cantidadOrdenes() {
        return jdbc.queryForObject("select count(*) from ordenes_trabajo", Long.class)
                + jdbc.queryForObject("select count(*) from items_orden", Long.class)
                + jdbc.queryForObject("select count(*) from eventos_orden", Long.class);
    }

    private static void esError(ResultActions r, int status, String codigo, String mensaje) throws Exception {
        r.andExpect(status().is(status))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.mensaje").value(mensaje));
    }

    /** 400 VALIDACION con un solo campo y su mensaje, y no se creó ninguna OT. */
    private void esValidacion(Object cuerpo, String campo, String mensaje) throws Exception {
        ResultActions r = crearOt(cuerpo);
        esError(r, 400, "VALIDACION", mensaje);
        JsonNode respuesta = leer(r);
        assertThat(campos(respuesta.get("campos"))).containsExactly(campo);
        assertThat(respuesta.get("campos").get(campo).asString()).isEqualTo(mensaje);
        assertThat(cantidadOrdenes()).isZero();
    }

    /** Un 404 o 409 sin campos, y no se creó ninguna OT. */
    private void esRechazo(Object cuerpo, int status, String codigo, String mensaje) throws Exception {
        ResultActions r = crearOt(cuerpo);
        esError(r, status, codigo, mensaje);
        assertThat(leer(r).get("campos").isEmpty()).isTrue();
        assertThat(cantidadOrdenes()).isZero();
    }

    // --- Crear ---

    /**
     * CA: equipo, tipo de servicio, fecha de hoy y técnico activos → 201 con Location, estado ASIGNADA, número nuevo,
     * checklist copiado sin respuestas y un evento de estado inicial con estado anterior vacío. La respuesta tiene la
     * forma completa del issue (S4: fotos, notasVoz, historialEquipo vacíos; observaciones y conformidad null).
     */
    @Test
    void crearConTecnicoDa201AsignadaConChecklistCopiadoYEventoInicial() throws Exception {
        Instant antes = Instant.now().minusSeconds(1);
        ResultActions r = crearOt(ordenValida())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ASIGNADA"))
                .andExpect(jsonPath("$.fechaProgramada").value(hoy().toString()))
                .andExpect(jsonPath("$.instrucciones").value("Llevar filtro de aire de repuesto."))
                .andExpect(jsonPath("$.fotosAntesMinimas").value(1))
                .andExpect(jsonPath("$.fotosDespuesMinimas").value(1))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.cliente.id").value(frigorifico.getId().toString()))
                .andExpect(jsonPath("$.cliente.nombre").value("Frigorífico Sur"))
                .andExpect(jsonPath("$.sede.id").value(planta.getId().toString()))
                .andExpect(jsonPath("$.sede.nombre").value("Planta Quilmes"))
                .andExpect(jsonPath("$.sede.direccion").value("Av. Calchaquí 1200, Quilmes"))
                .andExpect(jsonPath("$.sede.contactoNombre").value("Marcos Díaz"))
                .andExpect(jsonPath("$.sede.contactoTelefono").value("+54 11 4444-1111"))
                .andExpect(jsonPath("$.equipo.id").value(compresor))
                .andExpect(jsonPath("$.equipo.codigo").value("COMP-014"))
                .andExpect(jsonPath("$.equipo.nombre").value("Compresor de tornillo"))
                .andExpect(jsonPath("$.equipo.marca").value("Atlas"))
                .andExpect(jsonPath("$.equipo.modelo").value("GA-30"))
                .andExpect(jsonPath("$.equipo.numeroSerie").value("AI123456"))
                .andExpect(jsonPath("$.equipo.categoria.id").value(MAQUINARIA))
                .andExpect(jsonPath("$.equipo.categoria.nombre").value("Maquinaria pesada"))
                .andExpect(jsonPath("$.equipo.atributos[0].atributoId").value(HOROMETRO))
                .andExpect(jsonPath("$.equipo.atributos[0].nombre").value("Horómetro"))
                .andExpect(jsonPath("$.equipo.atributos[0].tipoDato").value("NUMERO"))
                .andExpect(jsonPath("$.equipo.atributos[0].unidad").value("h"))
                .andExpect(jsonPath("$.equipo.atributos[0].valor").value(4520.5))
                .andExpect(jsonPath("$.tipoServicio.id").value(PREVENTIVO_250))
                .andExpect(jsonPath("$.tipoServicio.nombre").value("Mantenimiento preventivo 250 h"))
                .andExpect(jsonPath("$.tecnico.id").value(ana.getId().toString()))
                .andExpect(jsonPath("$.tecnico.nombre").value("Ana Pérez"))
                .andExpect(jsonPath("$.creadaPor.id").value(admin.getId().toString()))
                .andExpect(jsonPath("$.creadaPor.nombre").value("Luis Gómez"))
                .andExpect(jsonPath("$.checklist.length()").value(4))
                .andExpect(jsonPath("$.checklist[0].posicion").value(1))
                .andExpect(jsonPath("$.checklist[0].texto").value("¿El filtro de aire está limpio?"))
                .andExpect(jsonPath("$.checklist[0].tipoRespuesta").value("SI_NO"))
                .andExpect(jsonPath("$.checklist[0].obligatorio").value(true))
                .andExpect(jsonPath("$.checklist[1].posicion").value(2))
                .andExpect(jsonPath("$.checklist[1].texto").value("Presión de aceite"))
                .andExpect(jsonPath("$.checklist[1].tipoRespuesta").value("NUMERO"))
                .andExpect(jsonPath("$.checklist[1].unidad").value("psi"))
                .andExpect(jsonPath("$.checklist[2].tipoRespuesta").value("OPCION"))
                .andExpect(jsonPath("$.checklist[2].opciones[0]").value("Bueno"))
                .andExpect(jsonPath("$.checklist[2].opciones[1]").value("Regular"))
                .andExpect(jsonPath("$.checklist[2].opciones[2]").value("Malo"))
                .andExpect(jsonPath("$.checklist[3].posicion").value(4))
                .andExpect(jsonPath("$.checklist[3].tipoRespuesta").value("TEXTO"))
                .andExpect(jsonPath("$.checklist[3].obligatorio").value(false))
                .andExpect(jsonPath("$.fotos.length()").value(0))
                .andExpect(jsonPath("$.notasVoz.length()").value(0))
                .andExpect(jsonPath("$.historialEquipo.length()").value(0))
                .andExpect(jsonPath("$.eventos.length()").value(1))
                .andExpect(jsonPath("$.eventos[0].estadoNuevo").value("ASIGNADA"))
                .andExpect(jsonPath("$.eventos[0].usuario.id").value(admin.getId().toString()))
                .andExpect(jsonPath("$.eventos[0].usuario.nombre").value("Luis Gómez"));
        JsonNode ot = leer(r);
        String id = ot.get("id").asString();
        r.andExpect(header().string("Location", "/api/ordenes/" + id));

        assertThat(campos(ot)).isEqualTo(FORMA_OT);
        assertThat(campos(ot.get("cliente"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(campos(ot.get("sede"))).isEqualTo(FORMA_SEDE);
        assertThat(campos(ot.get("equipo"))).isEqualTo(FORMA_EQUIPO);
        assertThat(campos(ot.get("equipo").get("categoria"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(campos(ot.get("tipoServicio"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(campos(ot.get("tecnico"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(campos(ot.get("creadaPor"))).isEqualTo(FORMA_REFERENCIA);
        assertThat(ot.get("numero").asLong()).isPositive();
        assertThat(ot.get("iniciadaEn").isNull()).isTrue();
        assertThat(ot.get("finalizadaEn").isNull()).isTrue();
        assertThat(ot.get("observaciones").isNull()).isTrue();
        assertThat(ot.get("conformidad").isNull()).isTrue();
        Instant creadaEn = Instant.parse(ot.get("creadaEn").asString());
        assertThat(creadaEn).isBetween(antes, Instant.now().plusSeconds(1));
        assertThat(ot.get("creadaEn").asString()).endsWith("Z");

        Set<String> idsItems = new HashSet<>();
        for (JsonNode item : ot.get("checklist")) {
            assertThat(campos(item)).isEqualTo(FORMA_ITEM);
            idsItems.add(UUID.fromString(item.get("id").asString()).toString());
            for (String valor : List.of("valorSiNo", "valorOpcion", "valorNumero", "valorTexto", "respondidoEn")) {
                assertThat(item.get(valor).isNull()).as(valor).isTrue();
            }
        }
        assertThat(idsItems).hasSize(4);
        assertThat(ot.get("checklist").get(0).get("opciones").isNull()).isTrue();
        assertThat(ot.get("checklist").get(0).get("unidad").isNull()).isTrue();

        JsonNode evento = ot.get("eventos").get(0);
        assertThat(campos(evento)).isEqualTo(FORMA_EVENTO);
        assertThat(evento.get("estadoAnterior").isNull()).isTrue();
        assertThat(Instant.parse(evento.get("ocurridoEn").asString())).isEqualTo(creadaEn);

        Map<String, Object> fila = jdbc.queryForMap("select numero, estado, tecnico_id::text as tecnico,"
                + " creada_por::text as creada_por, version from ordenes_trabajo where id = ?::uuid", id);
        assertThat(((Number) fila.get("numero")).longValue()).isEqualTo(ot.get("numero").asLong());
        assertThat(fila.get("estado")).isEqualTo("ASIGNADA");
        assertThat(fila.get("tecnico")).isEqualTo(ana.getId().toString());
        assertThat(fila.get("creada_por")).isEqualTo(admin.getId().toString());
        assertThat(jdbc.queryForObject("select count(*) from items_orden where orden_id = ?::uuid and"
                + " respondido_en is null and valor_si_no is null and valor_opcion is null and valor_numero is null"
                + " and valor_texto is null", Long.class, id)).isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from eventos_orden where orden_id = ?::uuid and"
                + " estado_anterior is null and estado_nuevo = 'ASIGNADA'", Long.class, id)).isEqualTo(1);
    }

    /** CA: "Dejar sin asignar" → 201 con estado PENDIENTE y tecnico null; el evento inicial lleva PENDIENTE. */
    @Test
    void crearSinTecnicoDa201PendienteYTecnicoNull() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.remove("tecnicoId");
        JsonNode ot = leer(crearOt(pedido).andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.eventos[0].estadoNuevo").value("PENDIENTE")));
        assertThat(ot.has("tecnico")).isTrue();
        assertThat(ot.get("tecnico").isNull()).isTrue();
        assertThat(ot.get("eventos").get(0).get("estadoAnterior").isNull()).isTrue();

        Map<String, Object> conNull = ordenValida();
        conNull.put("tecnicoId", null);
        conNull.put("instrucciones", null);
        crearOt(conNull).andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.instrucciones").isEmpty());
    }

    /** CA "un número nuevo" y S3: cada OT recibe el siguiente número correlativo. */
    @Test
    void cadaOtRecibeElSiguienteNumero() throws Exception {
        long primero = leer(crearOt(ordenValida()).andExpect(status().isCreated())).get("numero").asLong();
        long segundo = leer(crearOt(ordenValida()).andExpect(status().isCreated())).get("numero").asLong();
        assertThat(segundo).isEqualTo(primero + 1);
    }

    /** S3: dos creaciones simultáneas reciben números distintos (secuencia de la base, no max()+1). */
    @Test
    void creacionesSimultaneasRecibenNumerosDistintos() throws Exception {
        int cantidad = 6;
        ExecutorService hilos = Executors.newFixedThreadPool(cantidad);
        try {
            CountDownLatch largada = new CountDownLatch(1);
            byte[] cuerpo = json.writeValueAsBytes(ordenValida());
            Callable<Long> crear = () -> {
                largada.await();
                MvcResult r = mvc.perform(post(RUTA).header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andReturn();
                assertThat(r.getResponse().getStatus()).isEqualTo(201);
                return json.readTree(r.getResponse().getContentAsString()).get("numero").asLong();
            };
            List<Future<Long>> resultados = new java.util.ArrayList<>();
            for (int i = 0; i < cantidad; i++) {
                resultados.add(hilos.submit(crear));
            }
            largada.countDown();
            Set<Long> numeros = new HashSet<>();
            for (Future<Long> f : resultados) {
                numeros.add(f.get(30, TimeUnit.SECONDS));
            }
            assertThat(numeros).hasSize(cantidad);
            assertThat(jdbc.queryForObject("select count(distinct numero) from ordenes_trabajo", Long.class))
                    .isEqualTo(cantidad);
        } finally {
            hilos.shutdownNow();
        }
    }

    /** Instrucciones con espacios alrededor se guardan recortadas; en blanco cuentan como ausentes. */
    @Test
    void instruccionesSeRecortanYEnBlancoSonNull() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("instrucciones", "  Revisar correas.  ");
        crearOt(pedido).andExpect(status().isCreated()).andExpect(jsonPath("$.instrucciones").value("Revisar correas."));
        pedido.put("instrucciones", "   ");
        crearOt(pedido).andExpect(status().isCreated()).andExpect(jsonPath("$.instrucciones").isEmpty());
    }

    /** Fecha futura y 2000 caracteres de instrucciones se aceptan (borde). */
    @Test
    void fechaFuturaYDosMilCaracteresSeAceptan() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("fechaProgramada", hoy().plusDays(30).toString());
        pedido.put("instrucciones", "a".repeat(2000));
        crearOt(pedido).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fechaProgramada").value(hoy().plusDays(30).toString()));
    }

    // --- 400 VALIDACION ---

    @Test
    void sinEquipoDa400EnEquipoId() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.remove("equipoId");
        esValidacion(pedido, "equipoId", MSJ_EQUIPO);
    }

    @Test
    void sinTipoServicioDa400EnTipoServicioId() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("tipoServicioId", null);
        esValidacion(pedido, "tipoServicioId", MSJ_TIPO);
    }

    @Test
    void sinFechaDa400LaFechaEsObligatoria() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.remove("fechaProgramada");
        esValidacion(pedido, "fechaProgramada", MSJ_FECHA);
        pedido.put("fechaProgramada", "  ");
        esValidacion(pedido, "fechaProgramada", MSJ_FECHA);
    }

    @Test
    void fechaInvalidaDa400LaFechaNoEsValida() throws Exception {
        for (Object fecha : List.of("2026-02-30", "16/03/2026", "mañana", "2026-3-16", 20260316)) {
            Map<String, Object> pedido = ordenValida();
            pedido.put("fechaProgramada", fecha);
            esValidacion(pedido, "fechaProgramada", MSJ_FECHA_INVALIDA);
        }
    }

    /** CA: una fecha de ayer → 400 con el campo fechaProgramada "La fecha no puede ser anterior a hoy.". */
    @Test
    void fechaDeAyerDa400AnteriorAHoy() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("fechaProgramada", "2026-03-13");
        esValidacion(pedido, "fechaProgramada", MSJ_FECHA_PASADA);
    }

    /** R3-001: el borde exacto con el reloj fijo en 2026-03-14: ese mismo día se acepta. */
    @Test
    void fechaDeHoyDelRelojSeAcepta() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("fechaProgramada", "2026-03-14");
        crearOt(pedido).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fechaProgramada").value("2026-03-14"));
    }

    /**
     * R3-001: "hoy" es el día de Buenos Aires. A las 01:00 UTC del 16 todavía es 15 en Buenos Aires (22:00), así que el
     * 15 se acepta aunque en UTC ya sea ayer.
     */
    @Test
    void hoyEsElDiaDeBuenosAiresAunqueEnUtcYaSeaManana() throws Exception {
        reloj.fijar(Instant.parse("2026-03-16T01:00:00Z"));
        Map<String, Object> pedido = ordenValida();
        pedido.put("fechaProgramada", "2026-03-15");
        crearOt(pedido).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fechaProgramada").value("2026-03-15"));
    }

    /** R3-001: a las 00:00 del 16 en Buenos Aires (03:00 UTC) el 15 ya es ayer. */
    @Test
    void aLaMedianocheDeBuenosAiresElDiaAnteriorYaEsAyer() throws Exception {
        reloj.fijar(Instant.parse("2026-03-16T03:00:00Z"));
        Map<String, Object> pedido = ordenValida();
        pedido.put("fechaProgramada", "2026-03-15");
        esValidacion(pedido, "fechaProgramada", MSJ_FECHA_PASADA);
    }

    /** CA: instrucciones de 2001 caracteres → 400 con el mensaje de la tabla. */
    @Test
    void instruccionesDeDosMilUnCaracteresDa400() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("instrucciones", "a".repeat(2001));
        esValidacion(pedido, "instrucciones", MSJ_INSTRUCCIONES);
    }

    @Test
    void tecnicoIdQueNoEsUnUuidDa400ElTecnicoNoEsValido() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("tecnicoId", "ana");
        esValidacion(pedido, "tecnicoId", MSJ_TECNICO);
    }

    // --- 404 ---

    /** CA: equipo inexistente → 404 EQUIPO_NO_ENCONTRADO y no se crea la OT. */
    @Test
    void equipoInexistenteDa404() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("equipoId", UUID.randomUUID().toString());
        esRechazo(pedido, 404, "EQUIPO_NO_ENCONTRADO", "El equipo no existe.");
    }

    /** CA: tipoServicioId inexistente → 404 TIPO_SERVICIO_NO_ENCONTRADO y no se crea la OT. */
    @Test
    void tipoServicioInexistenteDa404() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("tipoServicioId", UUID.randomUUID().toString());
        esRechazo(pedido, 404, "TIPO_SERVICIO_NO_ENCONTRADO", "El tipo de servicio no existe.");
    }

    /** Técnico inexistente, o un usuario que no es técnico → 404 TECNICO_NO_ENCONTRADO. */
    @Test
    void tecnicoInexistenteDa404() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("tecnicoId", UUID.randomUUID().toString());
        esRechazo(pedido, 404, "TECNICO_NO_ENCONTRADO", "El técnico no existe.");
        pedido.put("tecnicoId", admin.getId().toString());
        esRechazo(pedido, 404, "TECNICO_NO_ENCONTRADO", "El técnico no existe.");
    }

    // --- 409 ---

    private static final String MSJ_EQUIPO_INACTIVO =
            "El equipo no está disponible: él, su sede o su cliente están dados de baja.";

    @Test
    void equipoDadoDeBajaDa409EquipoInactivo() throws Exception {
        conAdmin(delete("/api/equipos/" + compresor)).andExpect(status().isNoContent());
        esRechazo(ordenValida(), 409, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
    }

    /** CA: equipo cuya sede está dada de baja → 409 EQUIPO_INACTIVO. */
    @Test
    void equipoDeSedeDadaDeBajaDa409EquipoInactivo() throws Exception {
        conAdmin(delete("/api/sedes/" + planta.getId())).andExpect(status().isNoContent());
        esRechazo(ordenValida(), 409, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
    }

    @Test
    void equipoDeClienteDadoDeBajaDa409EquipoInactivo() throws Exception {
        conAdmin(delete("/api/clientes/" + frigorifico.getId())).andExpect(status().isNoContent());
        esRechazo(ordenValida(), 409, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
    }

    @Test
    void tipoServicioDadoDeBajaDa409TipoServicioInactivo() throws Exception {
        String tipo = crearTipo("Inspección", 1, 1, List.of(item("¿Arranca?")));
        conAdmin(delete("/api/tipos-servicio/" + tipo)).andExpect(status().isNoContent());
        esRechazo(orden(compresor, tipo, hoy().toString(), null), 409, "TIPO_SERVICIO_INACTIVO",
                "El tipo de servicio no está disponible.");
    }

    /** CA: tipo de servicio de otra categoría que la del equipo → 409 TIPO_SERVICIO_NO_APLICA y no se crea la OT. */
    @Test
    void tipoServicioDeOtraCategoriaDa409NoAplica() throws Exception {
        esRechazo(orden(compresor, PREVENTIVO_CLIMA, hoy().toString(), null), 409, "TIPO_SERVICIO_NO_APLICA",
                "El tipo de servicio no corresponde a la categoría del equipo.");
    }

    /** S2: tipo de servicio sin ítems → 409 TIPO_SERVICIO_SIN_CHECKLIST. */
    @Test
    void tipoServicioSinItemsDa409SinChecklist() throws Exception {
        String tipo = crearTipo("Inspección", 1, 1, List.of(item("¿Arranca?")));
        jdbc.update("update tipos_servicio set items = '[]'::jsonb where id = ?::uuid", tipo);
        esRechazo(orden(compresor, tipo, hoy().toString(), null), 409, "TIPO_SERVICIO_SIN_CHECKLIST",
                "El tipo de servicio no tiene checklist.");
    }

    /** CA: técnico dado de baja → 409 TECNICO_INACTIVO. */
    @Test
    void tecnicoDadoDeBajaDa409TecnicoInactivo() throws Exception {
        Map<String, Object> pedido = ordenValida();
        pedido.put("tecnicoId", tecnicoDeBaja.getId().toString());
        esRechazo(pedido, 409, "TECNICO_INACTIVO", "El técnico no está disponible.");
    }

    // --- Copia de la plantilla ---

    /**
     * CA: un tipo con 2 fotos mínimas de antes → la OT guarda fotosAntesMinimas 2 aunque el tipo cambie después; el
     * checklist de la OT tampoco cambia, y una OT nueva toma la plantilla nueva (CU-14, criterios que esperaban a CU-06).
     */
    @Test
    void laOtConservaFotosMinimasYChecklistAunqueCambieLaPlantilla() throws Exception {
        String tipo = crearTipo("Inspección", 2, 3, List.of(item("¿Arranca?")));
        String id = leer(crearOt(orden(compresor, tipo, hoy().toString(), null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fotosAntesMinimas").value(2))
                .andExpect(jsonPath("$.fotosDespuesMinimas").value(3))).get("id").asString();

        Map<String, Object> edicion = tipo("Inspección completa", 4, 5, List.of(item("¿Enciende?"), item("¿Pierde?")));
        edicion.remove("categoriaId");
        conAdmin(put("/api/tipos-servicio/" + tipo), edicion).andExpect(status().isOk());

        Map<String, Object> fila = jdbc.queryForMap(
                "select fotos_antes_minimas, fotos_despues_minimas from ordenes_trabajo where id = ?::uuid", id);
        assertThat(fila.get("fotos_antes_minimas")).isEqualTo(2);
        assertThat(fila.get("fotos_despues_minimas")).isEqualTo(3);
        assertThat(jdbc.queryForList("select texto from items_orden where orden_id = ?::uuid order by posicion",
                String.class, id)).containsExactly("¿Arranca?");

        crearOt(orden(compresor, tipo, hoy().toString(), null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fotosAntesMinimas").value(4))
                .andExpect(jsonPath("$.fotosDespuesMinimas").value(5))
                .andExpect(jsonPath("$.checklist.length()").value(2))
                .andExpect(jsonPath("$.checklist[0].texto").value("¿Enciende?"));
    }

    // --- Orden de los errores ---

    /** S1: los 404 van antes que los 409; un técnico inexistente da 404 aunque el equipo esté de baja. */
    @Test
    void tecnicoInexistenteDa404AunqueElEquipoEsteDeBaja() throws Exception {
        conAdmin(delete("/api/equipos/" + compresor)).andExpect(status().isNoContent());
        Map<String, Object> pedido = ordenValida();
        pedido.put("tecnicoId", UUID.randomUUID().toString());
        esRechazo(pedido, 404, "TECNICO_NO_ENCONTRADO", "El técnico no existe.");
    }

    /** S1: un tipo de servicio inexistente da 404 aunque el cliente del equipo esté de baja. */
    @Test
    void tipoServicioInexistenteDa404AunqueElClienteEsteDeBaja() throws Exception {
        jdbc.update("update clientes set activo = false where id = ?", frigorifico.getId());
        Map<String, Object> pedido = ordenValida();
        pedido.put("tipoServicioId", UUID.randomUUID().toString());
        esRechazo(pedido, 404, "TIPO_SERVICIO_NO_ENCONTRADO", "El tipo de servicio no existe.");
    }

    /** S1: solo la sede de baja (el equipo sigue activo) alcanza para 409 EQUIPO_INACTIVO. */
    @Test
    void soloLaSedeDeBajaDa409EquipoInactivo() throws Exception {
        jdbc.update("update sedes set activo = false where id = ?", planta.getId());
        assertThat(jdbc.queryForObject("select activo from equipos where id = ?::uuid", Boolean.class, compresor))
                .isTrue();
        esRechazo(ordenValida(), 409, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
    }

    /** S1: solo el cliente de baja (sede y equipo activos) alcanza para 409 EQUIPO_INACTIVO. */
    @Test
    void soloElClienteDeBajaDa409EquipoInactivo() throws Exception {
        jdbc.update("update clientes set activo = false where id = ?", frigorifico.getId());
        esRechazo(ordenValida(), 409, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
    }

    /** S1: con equipo de baja, tipo de otra categoría y técnico de baja, gana EQUIPO_INACTIVO (orden de la tabla). */
    @Test
    void equipoInactivoVaAntesQueNoAplicaYTecnicoInactivo() throws Exception {
        conAdmin(delete("/api/equipos/" + compresor)).andExpect(status().isNoContent());
        esRechazo(orden(compresor, PREVENTIVO_CLIMA, hoy().toString(), tecnicoDeBaja.getId().toString()), 409,
                "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
    }

    /** S1: con tipo de otra categoría y técnico de baja, gana TIPO_SERVICIO_NO_APLICA. */
    @Test
    void noAplicaVaAntesQueTecnicoInactivo() throws Exception {
        esRechazo(orden(compresor, PREVENTIVO_CLIMA, hoy().toString(), tecnicoDeBaja.getId().toString()), 409,
                "TIPO_SERVICIO_NO_APLICA", "El tipo de servicio no corresponde a la categoría del equipo.");
    }

    /** S3: un pedido rechazado no deja OT; después de una creada, un rechazo y otra creada hay exactamente 2. */
    @Test
    void unPedidoRechazadoNoDejaNingunaOt() throws Exception {
        crearOt(ordenValida()).andExpect(status().isCreated());
        Map<String, Object> pedido = ordenValida();
        pedido.put("tecnicoId", tecnicoDeBaja.getId().toString());
        crearOt(pedido).andExpect(status().isConflict());
        crearOt(ordenValida()).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("select count(*) from ordenes_trabajo", Long.class)).isEqualTo(2);
    }

    /**
     * S1 paso 3: las opciones y la unidad copiadas no cambian al editar la plantilla, y los ítems de la OT siguen ahí
     * después de dar de baja el tipo de servicio.
     */
    @Test
    void laOtConservaOpcionesYUnidadAunqueCambieOSeDeDeBajaLaPlantilla() throws Exception {
        Map<String, Object> estado = new HashMap<>();
        estado.put("texto", "Estado");
        estado.put("tipoRespuesta", "OPCION");
        estado.put("obligatorio", true);
        estado.put("opciones", List.of("A", "B"));
        Map<String, Object> presion = new HashMap<>();
        presion.put("texto", "Presión");
        presion.put("tipoRespuesta", "NUMERO");
        presion.put("obligatorio", false);
        presion.put("unidad", "psi");
        String tipo = crearTipo("Inspección", 2, 2, List.of(estado, presion));
        String id = leer(crearOt(orden(compresor, tipo, hoy().toString(), null)).andExpect(status().isCreated()))
                .get("id").asString();

        Map<String, Object> estadoNuevo = new HashMap<>(estado);
        estadoNuevo.put("opciones", List.of("X", "Y", "Z"));
        Map<String, Object> presionNueva = new HashMap<>(presion);
        presionNueva.put("unidad", "bar");
        Map<String, Object> edicion = tipo("Inspección", 1, 1, List.of(presionNueva, estadoNuevo));
        edicion.remove("categoriaId");
        conAdmin(put("/api/tipos-servicio/" + tipo), edicion).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select opciones::text from items_orden where orden_id = ?::uuid and posicion = 1",
                String.class, id)).isEqualTo("[\"A\", \"B\"]");
        assertThat(jdbc.queryForObject("select unidad from items_orden where orden_id = ?::uuid and posicion = 2",
                String.class, id)).isEqualTo("psi");

        conAdmin(delete("/api/tipos-servicio/" + tipo)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from items_orden where orden_id = ?::uuid", Long.class, id))
                .isEqualTo(2);
    }

    // --- Seguridad ---

    /** CA: un técnico con sesión → 403 SIN_PERMISO y no se crea nada. */
    @Test
    void tecnicoDa403SinPermiso() throws Exception {
        String tokenTecnico = tokenDe("ana@empresa.com");
        ResultActions r = mvc.perform(post(RUTA).header("Authorization", "Bearer " + tokenTecnico)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(ordenValida())));
        esError(r, 403, "SIN_PERMISO", "No tienes permiso para esta acción.");
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void sinTokenDa401NoAutenticado() throws Exception {
        ResultActions r = mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(ordenValida())));
        esError(r, 401, "NO_AUTENTICADO", "Tu sesión no es válida o venció.");
        assertThat(cantidadOrdenes()).isZero();
    }

    // --- S5: la lista de tipos de servicio del formulario ---

    /**
     * S5: GET /api/tipos-servicio?categoriaId={categoría del equipo}&activo=true devuelve solo los de esa categoría, cada
     * uno con id, nombre, fotosAntesMinimas, fotosDespuesMinimas y cantidadItems.
     */
    @Test
    void listaDeTiposDeServicioDelFormularioFiltraPorCategoriaYTraeLosDatos() throws Exception {
        JsonNode pagina = leer(conAdmin(get("/api/tipos-servicio").param("categoriaId", MAQUINARIA)
                .param("activo", "true")).andExpect(status().isOk()));
        assertThat(pagina.get("contenido").size()).isEqualTo(2);
        for (JsonNode t : pagina.get("contenido")) {
            assertThat(campos(t)).contains("id", "nombre", "fotosAntesMinimas", "fotosDespuesMinimas",
                    "cantidadItems");
            assertThat(t.get("categoria").get("id").asString()).isEqualTo(MAQUINARIA);
        }
        JsonNode preventivo = pagina.get("contenido").valueStream()
                .filter(t -> t.get("id").asString().equals(PREVENTIVO_250)).findFirst().orElseThrow();
        assertThat(preventivo.get("cantidadItems").asInt()).isEqualTo(4);
        assertThat(preventivo.get("fotosAntesMinimas").asInt()).isEqualTo(1);
    }
}
