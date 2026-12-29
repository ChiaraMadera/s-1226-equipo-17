package com.fieldflow.ordenes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fieldflow.TestcontainersConfiguration;
import com.fieldflow.auth.Rol;
import com.fieldflow.auth.TecnicoService;
import com.fieldflow.auth.Usuario;
import com.fieldflow.auth.UsuarioRepository;
import com.fieldflow.catalogo.TipoServicioService;
import com.fieldflow.clientes.Cliente;
import com.fieldflow.clientes.ClienteRepository;
import com.fieldflow.clientes.ClienteService;
import com.fieldflow.clientes.Sede;
import com.fieldflow.clientes.SedeRepository;
import com.fieldflow.clientes.SedeService;
import com.fieldflow.equipos.EquipoService;
import com.fieldflow.ordenes.dto.CrearOrdenRequest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * CU-06 S7 (R4-001): crear una OT y dar de baja, al mismo tiempo, su equipo, la sede, el cliente, el tipo de servicio
 * o el técnico. Crear una OT toma un bloqueo compartido (SELECT ... FOR SHARE) sobre esas cinco filas y cada baja un
 * bloqueo de escritura (SELECT ... FOR UPDATE) sobre la suya, así que se esperan una a otra. Contra Postgres real:
 * <ul>
 * <li>una creación sin confirmar cuando llega la baja: la baja espera, cuenta la OT nueva y responde 409
 * ..._CON_OT_ABIERTAS (equipo, sede, cliente, técnico); la entidad sigue activa. El tipo de servicio no tiene esa regla
 * (#14: "Las OT existentes no se ven afectadas"): su baja espera y responde 204;</li>
 * <li>una baja sin confirmar cuando llega la creación: la creación espera, ve la baja y responde 409 EQUIPO_INACTIVO,
 * TIPO_SERVICIO_INACTIVO o TECNICO_INACTIVO sin crear nada;</li>
 * <li>dos creaciones sobre el mismo equipo, tipo y técnico no se esperan (el bloqueo compartido no las ordena);</li>
 * <li>el tipo de servicio bloqueado más de 5 s: 409 TIPO_SERVICIO_OCUPADO (el código de CU-14) y no se crea nada.</li>
 * </ul>
 * En las carreras se comprueba que el pedido realmente esperó a la otra transacción, como en
 * {@code EquipoCategoriaBloqueoIntegrationTest}.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class OrdenBajaBloqueoIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String MAQUINARIA = "0c13a000-0000-4000-8000-000000000001";
    private static final String EJEMPLOS = "'" + MAQUINARIA + "', '0c13a000-0000-4000-8000-000000000002'";
    private static final String HOROMETRO = "0c13b000-0000-4000-8000-000000000101";
    private static final String COMBUSTIBLE = "0c13b000-0000-4000-8000-000000000102";
    private static final String TIPOS_EJEMPLO = "'0c14a000-0000-4000-8000-000000000001', "
            + "'0c14a000-0000-4000-8000-000000000002', '0c14a000-0000-4000-8000-000000000003'";
    private static final String MSJ_EQUIPO_INACTIVO =
            "El equipo no está disponible: él, su sede o su cliente están dados de baja.";

    private static final long ESPERA_SEGUNDOS = 30;
    private static final Duration TOPE_DEL_BLOQUEO = Duration.ofSeconds(5);
    /** Cuánto se deja esperando el pedido antes de confirmar la otra transacción (menos que el tope de 5 s). */
    private static final long PAUSA_MS = 1000;

    @Autowired
    MockMvc mvc;
    @Autowired
    OrdenService ordenes;
    @Autowired
    EquipoService equipos;
    @Autowired
    SedeService sedeService;
    @Autowired
    ClienteService clienteService;
    @Autowired
    TipoServicioService tipos;
    @Autowired
    TecnicoService tecnicos;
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
    PlatformTransactionManager transacciones;
    @Autowired
    Clock reloj;

    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService otraTransaccion = Executors.newSingleThreadExecutor();
    private final ExecutorService pedidos = Executors.newSingleThreadExecutor();

    private String tokenAdmin;
    private Usuario admin;
    private Usuario ana;
    private Cliente frigorifico;
    private Sede planta;
    private UUID compresor;
    private UUID inspeccion;

    @BeforeEach
    void cargarDatos() throws Exception {
        borrarDatos();
        usuarios.deleteAll();
        admin = usuarios.save(new Usuario("Luis Gómez", "luis@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.ADMIN));
        ana = usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.TECNICO));
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "luis@empresa.com", "password", PASSWORD))))
                .andReturn();
        tokenAdmin = json.readTree(r.getResponse().getContentAsString()).get("token").asString();
        frigorifico = clientes.save(new Cliente("Frigorífico Sur", null, null));
        planta = sedes.save(new Sede(frigorifico.getId(), "Planta Quilmes", "Av. Calchaquí 1200", null, null));
        compresor = UUID.fromString(crear(post("/api/sedes/" + planta.getId() + "/equipos"), equipo()));
        inspeccion = UUID.fromString(crear(post("/api/tipos-servicio"), Map.of("categoriaId", MAQUINARIA, "nombre",
                "Inspección", "fotosAntesMinimas", 1, "fotosDespuesMinimas", 1, "items",
                List.of(Map.of("texto", "¿Arranca?", "tipoRespuesta", "SI_NO", "obligatorio", true)))));
    }

    @AfterEach
    void limpiar() {
        otraTransaccion.shutdownNow();
        pedidos.shutdownNow();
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

    // --- Datos y pedidos ---

    private static Map<String, Object> equipo() {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put(HOROMETRO, 4520.5);
        atributos.put(COMBUSTIBLE, "Diésel");
        Map<String, Object> e = new HashMap<>();
        e.put("codigo", "COMP-014");
        e.put("nombre", "Compresor de tornillo");
        e.put("categoriaId", MAQUINARIA);
        e.put("atributos", atributos);
        return e;
    }

    private String crear(MockHttpServletRequestBuilder pedido, Object cuerpo) throws Exception {
        MvcResult r = conAdmin(pedido.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
        assertThat(r.getResponse().getStatus()).as("alta (cuerpo: %s)", r.getResponse().getContentAsString())
                .isEqualTo(201);
        return json.readTree(r.getResponse().getContentAsString()).get("id").asString();
    }

    private String fecha() {
        return LocalDate.now(reloj).plusDays(30).toString();
    }

    /** El pedido de OT válido: el compresor, la inspección y Ana. */
    private CrearOrdenRequest pedidoOt() {
        return new CrearOrdenRequest(compresor, inspeccion, fecha(), null, ana.getId().toString());
    }

    private MockHttpServletRequestBuilder postOt() throws Exception {
        Map<String, Object> o = new HashMap<>();
        o.put("equipoId", compresor.toString());
        o.put("tipoServicioId", inspeccion.toString());
        o.put("fechaProgramada", fecha());
        o.put("tecnicoId", ana.getId().toString());
        return post("/api/ordenes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(o));
    }

    /** La OT sin confirmar de la otra transacción. */
    private Runnable crearOtSinConfirmar() {
        return () -> ordenes.crear(pedidoOt(), admin.getId());
    }

    private MvcResult conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin)).andReturn();
    }

    // --- Estado guardado ---

    private boolean activo(String tabla, UUID id) {
        return jdbc.queryForObject("select activo from " + tabla + " where id = ?", Boolean.class, id);
    }

    private long cantidadOrdenes() {
        return jdbc.queryForObject("select count(*) from ordenes_trabajo", Long.class);
    }

    private void esError(MvcResult r, String codigo, String mensaje) throws Exception {
        JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
        assertThat(r.getResponse().getStatus()).as("estado HTTP (excepción: %s, cuerpo: %s)",
                r.getResolvedException(), cuerpo).isEqualTo(409);
        assertThat(cuerpo.get("codigo").asString()).isEqualTo(codigo);
        assertThat(cuerpo.get("mensaje").asString()).isEqualTo(mensaje);
        assertThat(cuerpo.get("campos").isObject()).isTrue();
        assertThat(cuerpo.get("campos").isEmpty()).isTrue();
    }

    /**
     * Otra transacción hace {@code trabajo} (con lo que toma sus bloqueos) y no confirma hasta que el pedido lleva
     * {@link #PAUSA_MS} en curso. Devuelve la respuesta del pedido y comprueba que el pedido esperó a esa transacción:
     * respondió después de la orden de confirmar, tardó al menos {@link #PAUSA_MS} y no llegó al tope de 5 s. Mismo
     * esquema que {@code EquipoCategoriaBloqueoIntegrationTest} (CU-04 S3).
     */
    private MvcResult mientrasOtraTransaccionNoConfirma(Runnable trabajo, MockHttpServletRequestBuilder pedido)
            throws Exception {
        CountDownLatch trabajoHecho = new CountDownLatch(1);
        CountDownLatch confirmar = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Future<?> otra = otraTransaccion.submit(() -> tx.executeWithoutResult(estado -> {
            trabajo.run();
            trabajoHecho.countDown();
            try {
                confirmar.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }));
        try {
            if (!trabajoHecho.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)) {
                otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                throw new AssertionError("La otra transacción no hizo su trabajo.");
            }
            CountDownLatch pedidoEnCurso = new CountDownLatch(1);
            long[] inicioYFin = new long[2];
            Future<MvcResult> respuesta = pedidos.submit(() -> {
                inicioYFin[0] = System.nanoTime();
                pedidoEnCurso.countDown();
                MvcResult r = conAdmin(pedido);
                inicioYFin[1] = System.nanoTime();
                return r;
            });
            if (!pedidoEnCurso.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)) {
                throw new AssertionError("El pedido no empezó.");
            }
            Thread.sleep(PAUSA_MS);
            long ordenDeConfirmar = System.nanoTime();
            confirmar.countDown();
            otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            MvcResult r = respuesta.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            Duration espera = Duration.ofNanos(inicioYFin[1] - inicioYFin[0]);
            assertThat(inicioYFin[1]).as("el pedido respondió después de la orden de confirmar la otra transacción")
                    .isGreaterThanOrEqualTo(ordenDeConfirmar);
            assertThat(espera).as("el pedido esperó a que se confirmara la otra transacción")
                    .isGreaterThanOrEqualTo(Duration.ofMillis(PAUSA_MS));
            assertThat(espera).as("el pedido no venció la espera del bloqueo").isLessThan(TOPE_DEL_BLOQUEO);
            return r;
        } finally {
            confirmar.countDown();
        }
    }

    // --- La baja llega mientras se crea la OT ---

    /** S7: dar de baja el equipo mientras se crea una OT suya → espera y 409 EQUIPO_CON_OT_ABIERTAS. */
    @Test
    void bajaDelEquipoDuranteLaCreacionDeUnaOtDa409() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(crearOtSinConfirmar(), delete("/api/equipos/" + compresor));

        esError(r, "EQUIPO_CON_OT_ABIERTAS", "No se puede dar de baja: el equipo tiene OT sin finalizar.");
        assertThat(activo("equipos", compresor)).isTrue();
        assertThat(cantidadOrdenes()).isEqualTo(1);
    }

    @Test
    void bajaDeLaSedeDuranteLaCreacionDeUnaOtDa409() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(crearOtSinConfirmar(), delete("/api/sedes/" + planta.getId()));

        esError(r, "SEDE_CON_OT_ABIERTAS", "No se puede dar de baja: la sede tiene OT sin finalizar.");
        assertThat(activo("sedes", planta.getId())).isTrue();
        assertThat(cantidadOrdenes()).isEqualTo(1);
    }

    @Test
    void bajaDelClienteDuranteLaCreacionDeUnaOtDa409() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(crearOtSinConfirmar(),
                delete("/api/clientes/" + frigorifico.getId()));

        esError(r, "CLIENTE_CON_OT_ABIERTAS", "No se puede dar de baja: el cliente tiene OT sin finalizar.");
        assertThat(activo("clientes", frigorifico.getId())).isTrue();
        assertThat(cantidadOrdenes()).isEqualTo(1);
    }

    @Test
    void bajaDelTecnicoDuranteLaCreacionDeUnaOtDa409() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(crearOtSinConfirmar(), delete("/api/tecnicos/" + ana.getId()));

        esError(r, "TECNICO_CON_OT_ABIERTAS",
                "No se puede dar de baja: el técnico tiene OT sin finalizar. Reasígnalas primero.");
        assertThat(activo("usuarios", ana.getId())).isTrue();
        assertThat(cantidadOrdenes()).isEqualTo(1);
    }

    /**
     * S7 con #14: el tipo de servicio no tiene regla de OT abiertas ("Las OT existentes no se ven afectadas"). Su baja
     * espera a la creación y responde 204; la OT, creada antes de la baja, queda con su checklist copiado.
     */
    @Test
    void bajaDelTipoDuranteLaCreacionDeUnaOtEsperaYResponde204() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(crearOtSinConfirmar(),
                delete("/api/tipos-servicio/" + inspeccion));

        assertThat(r.getResponse().getStatus()).isEqualTo(204);
        assertThat(activo("tipos_servicio", inspeccion)).isFalse();
        assertThat(cantidadOrdenes()).isEqualTo(1);
    }

    // --- La creación llega mientras se da de baja ---

    /** S7: crear una OT mientras se da de baja el equipo → espera y 409 EQUIPO_INACTIVO, sin OT. */
    @Test
    void crearDuranteLaBajaDelEquipoDa409EquipoInactivo() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> equipos.darDeBaja(compresor), postOt());

        esError(r, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
        assertThat(activo("equipos", compresor)).isFalse();
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void crearDuranteLaBajaDeLaSedeDa409EquipoInactivo() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> sedeService.darDeBaja(planta.getId()), postOt());

        esError(r, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
        assertThat(activo("sedes", planta.getId())).isFalse();
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void crearDuranteLaBajaDelClienteDa409EquipoInactivo() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> clienteService.darDeBaja(frigorifico.getId()),
                postOt());

        esError(r, "EQUIPO_INACTIVO", MSJ_EQUIPO_INACTIVO);
        assertThat(activo("clientes", frigorifico.getId())).isFalse();
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void crearDuranteLaBajaDelTipoDa409TipoServicioInactivo() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> tipos.darDeBaja(inspeccion), postOt());

        esError(r, "TIPO_SERVICIO_INACTIVO", "El tipo de servicio no está disponible.");
        assertThat(activo("tipos_servicio", inspeccion)).isFalse();
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void crearDuranteLaBajaDelTecnicoDa409TecnicoInactivo() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> tecnicos.darDeBaja(ana.getId()), postOt());

        esError(r, "TECNICO_INACTIVO", "El técnico no está disponible.");
        assertThat(activo("usuarios", ana.getId())).isFalse();
        assertThat(cantidadOrdenes()).isZero();
    }

    // --- Dos creaciones ---

    /** S7: el bloqueo de crear es compartido: dos OT del mismo equipo, tipo y técnico no se esperan. */
    @Test
    void dosCreacionesSimultaneasNoSeEsperan() throws Exception {
        CountDownLatch creada = new CountDownLatch(1);
        CountDownLatch confirmar = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Future<?> otra = otraTransaccion.submit(() -> tx.executeWithoutResult(estado -> {
            ordenes.crear(pedidoOt(), admin.getId());
            creada.countDown();
            try {
                confirmar.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }));
        try {
            assertThat(creada.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)).as("la otra transacción creó su OT").isTrue();
            long inicio = System.nanoTime();
            MvcResult r = conAdmin(postOt());
            Duration espera = Duration.ofNanos(System.nanoTime() - inicio);

            assertThat(r.getResponse().getStatus()).as("cuerpo: %s", r.getResponse().getContentAsString())
                    .isEqualTo(201);
            assertThat(espera).as("no esperó a la otra creación").isLessThan(Duration.ofMillis(PAUSA_MS));
        } finally {
            confirmar.countDown();
            otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        }
        assertThat(cantidadOrdenes()).isEqualTo(2);
    }

    // --- Espera vencida ---

    /** S7: el tipo de servicio bloqueado más de 5 s (por ejemplo, una edición trabada) → 409 TIPO_SERVICIO_OCUPADO. */
    @Test
    void crearConElTipoBloqueadoMasDelTopeDa409TipoServicioOcupado() throws Exception {
        CountDownLatch bloqueado = new CountDownLatch(1);
        CountDownLatch soltar = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Future<?> otra = otraTransaccion.submit(() -> tx.executeWithoutResult(estado -> {
            jdbc.queryForObject("select id from tipos_servicio where id = ? for update", UUID.class, inspeccion);
            bloqueado.countDown();
            try {
                soltar.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }));
        MvcResult r;
        try {
            assertThat(bloqueado.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)).as("la otra transacción bloqueó").isTrue();
            long inicio = System.nanoTime();
            r = conAdmin(postOt());
            assertThat(Duration.ofNanos(System.nanoTime() - inicio)).as("el pedido esperó el bloqueo")
                    .isGreaterThanOrEqualTo(TOPE_DEL_BLOQUEO.minusMillis(100));
        } finally {
            soltar.countDown();
            otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        }
        esError(r, "TIPO_SERVICIO_OCUPADO",
                "El tipo de servicio está siendo modificado por otra persona. Intenta nuevamente.");
        assertThat(cantidadOrdenes()).isZero();
    }

    private static final String EQUIPO_OCUPADO = "El equipo está siendo modificado por otra persona. Intenta nuevamente.";
    private static final String SEDE_OCUPADA = "La sede está siendo modificada por otra persona. Intenta nuevamente.";
    private static final String CLIENTE_OCUPADO =
            "El cliente está siendo modificado por otra persona. Intenta nuevamente.";
    private static final String TECNICO_OCUPADO =
            "El técnico está siendo modificado por otra persona. Intenta nuevamente.";

    /**
     * Otra transacción bloquea la fila {@code id} de {@code tabla} ({@code modo}: "for update" o "for share") y no la
     * suelta hasta que el pedido respondió. Comprueba que el pedido esperó el tope de 5 s.
     */
    private MvcResult conFilaBloqueada(String tabla, UUID id, String modo, MockHttpServletRequestBuilder pedido)
            throws Exception {
        CountDownLatch bloqueado = new CountDownLatch(1);
        CountDownLatch soltar = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Future<?> otra = otraTransaccion.submit(() -> tx.executeWithoutResult(estado -> {
            jdbc.queryForObject("select id from " + tabla + " where id = ? " + modo, UUID.class, id);
            bloqueado.countDown();
            try {
                soltar.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }));
        try {
            if (!bloqueado.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)) {
                otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                throw new AssertionError("La otra transacción no tomó el bloqueo.");
            }
            long inicio = System.nanoTime();
            MvcResult r = conAdmin(pedido);
            assertThat(Duration.ofNanos(System.nanoTime() - inicio)).as("el pedido esperó el bloqueo")
                    .isGreaterThanOrEqualTo(TOPE_DEL_BLOQUEO.minusMillis(100));
            return r;
        } finally {
            soltar.countDown();
            otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        }
    }

    // --- Espera vencida al crear (L9(1)): la fila bloqueada FOR UPDATE más de 5 s ---

    @Test
    void crearConElEquipoBloqueadoDa409EquipoOcupado() throws Exception {
        esError(conFilaBloqueada("equipos", compresor, "for update", postOt()), "EQUIPO_OCUPADO", EQUIPO_OCUPADO);
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void crearConLaSedeBloqueadaDa409SedeOcupada() throws Exception {
        esError(conFilaBloqueada("sedes", planta.getId(), "for update", postOt()), "SEDE_OCUPADA", SEDE_OCUPADA);
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void crearConElClienteBloqueadoDa409ClienteOcupado() throws Exception {
        esError(conFilaBloqueada("clientes", frigorifico.getId(), "for update", postOt()), "CLIENTE_OCUPADO",
                CLIENTE_OCUPADO);
        assertThat(cantidadOrdenes()).isZero();
    }

    @Test
    void crearConElTecnicoBloqueadoDa409TecnicoOcupado() throws Exception {
        esError(conFilaBloqueada("usuarios", ana.getId(), "for update", postOt()), "TECNICO_OCUPADO",
                TECNICO_OCUPADO);
        assertThat(cantidadOrdenes()).isZero();
    }

    // --- Espera vencida al dar de baja (L9(1)): la fila retenida FOR SHARE más de 5 s ---

    @Test
    void bajaDelEquipoBloqueadoDa409EquipoOcupado() throws Exception {
        esError(conFilaBloqueada("equipos", compresor, "for share", delete("/api/equipos/" + compresor)),
                "EQUIPO_OCUPADO", EQUIPO_OCUPADO);
        assertThat(activo("equipos", compresor)).isTrue();
    }

    @Test
    void bajaDeLaSedeBloqueadaDa409SedeOcupada() throws Exception {
        esError(conFilaBloqueada("sedes", planta.getId(), "for share", delete("/api/sedes/" + planta.getId())),
                "SEDE_OCUPADA", SEDE_OCUPADA);
        assertThat(activo("sedes", planta.getId())).isTrue();
    }

    @Test
    void bajaDelClienteBloqueadoDa409ClienteOcupado() throws Exception {
        esError(conFilaBloqueada("clientes", frigorifico.getId(), "for share",
                delete("/api/clientes/" + frigorifico.getId())), "CLIENTE_OCUPADO", CLIENTE_OCUPADO);
        assertThat(activo("clientes", frigorifico.getId())).isTrue();
    }

    @Test
    void bajaDelTecnicoBloqueadoDa409TecnicoOcupado() throws Exception {
        esError(conFilaBloqueada("usuarios", ana.getId(), "for share", delete("/api/tecnicos/" + ana.getId())),
                "TECNICO_OCUPADO", TECNICO_OCUPADO);
        assertThat(activo("usuarios", ana.getId())).isTrue();
    }
}
