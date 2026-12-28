package com.fieldflow.equipos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.util.HashMap;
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
import com.fieldflow.auth.Usuario;
import com.fieldflow.auth.UsuarioRepository;
import com.fieldflow.catalogo.CategoriaService;
import com.fieldflow.catalogo.dto.CategoriaRequest;
import com.fieldflow.clientes.Cliente;
import com.fieldflow.clientes.ClienteRepository;
import com.fieldflow.clientes.Sede;
import com.fieldflow.clientes.SedeRepository;
import com.fieldflow.equipos.dto.EquipoRequest;

import jakarta.persistence.EntityManager;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * CU-04 S3: crear un equipo bloquea su categoría (SELECT ... FOR UPDATE, espera máxima 5 s), igual que la baja de la
 * categoría (CU-13), para que nunca quede un equipo activo en una categoría dada de baja. Contra Postgres real:
 * <ul>
 * <li>una baja de la categoría sin confirmar cuando llega el alta: el alta espera y responde 409 CATEGORIA_INACTIVA
 * sin crear nada;</li>
 * <li>un alta sin confirmar cuando llega la baja de la categoría: la baja espera, cuenta el equipo nuevo y responde 409
 * CATEGORIA_CON_EQUIPOS; la categoría sigue activa;</li>
 * <li>espera vencida: otra transacción retiene el bloqueo más de 5 s → 409 CATEGORIA_OCUPADA y no se crea nada;</li>
 * <li>dos altas con el mismo código en categorías distintas (no se esperan por la categoría): la base decide por el
 * índice único y la segunda responde 409 CODIGO_DUPLICADO, no 500.</li>
 * </ul>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class EquipoCategoriaBloqueoIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String EJEMPLOS = "'0c13a000-0000-4000-8000-000000000001', "
            + "'0c13a000-0000-4000-8000-000000000002'";
    private static final long ESPERA_SEGUNDOS = 30;
    private static final Duration TOPE_DEL_BLOQUEO = Duration.ofSeconds(5);
    /** Cuánto se deja esperando el pedido antes de confirmar la otra transacción (menos que el tope de 5 s). */
    private static final long PAUSA_MS = 1000;

    @Autowired
    MockMvc mvc;
    @Autowired
    CategoriaService categorias;
    @Autowired
    EquipoService equipos;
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
    EntityManager entityManager;

    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService otraTransaccion = Executors.newSingleThreadExecutor();
    private final ExecutorService pedidos = Executors.newSingleThreadExecutor();

    private String tokenAdmin;
    private Sede planta;
    private UUID categoria;

    @BeforeEach
    void cargarDatos() throws Exception {
        borrarDatos();
        usuarios.deleteAll();
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "beto@empresa.com", "password", PASSWORD))))
                .andReturn();
        tokenAdmin = json.readTree(r.getResponse().getContentAsString()).get("token").asString();
        Cliente acme = clientes.save(new Cliente("Acme", null, null));
        planta = sedes.save(new Sede(acme.getId(), "Planta", "Calle 1", null, null));
        categoria = categorias.crear(new CategoriaRequest("Bombas", List.of())).id();
    }

    @AfterEach
    void limpiar() {
        otraTransaccion.shutdownNow();
        pedidos.shutdownNow();
        borrarDatos();
    }

    private void borrarDatos() {
        jdbc.update("delete from equipos");
        jdbc.update("delete from sedes");
        jdbc.update("delete from clientes");
        jdbc.update("delete from tipos_servicio where categoria_id not in (" + EJEMPLOS + ")");
        jdbc.update("delete from atributos_categoria where categoria_id not in (" + EJEMPLOS + ")");
        jdbc.update("delete from categorias where id not in (" + EJEMPLOS + ")");
    }

    // --- Pedidos ---

    private MockHttpServletRequestBuilder crear(String codigo, UUID categoriaId) throws Exception {
        Map<String, Object> e = new HashMap<>();
        e.put("codigo", codigo);
        e.put("nombre", "Bomba");
        e.put("categoriaId", categoriaId);
        return post("/api/sedes/" + planta.getId() + "/equipos").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(e));
    }

    private MvcResult conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin)).andReturn();
    }

    // --- Estado guardado ---

    private boolean categoriaActiva() {
        return jdbc.queryForObject("select activo from categorias where id = ?", Boolean.class, categoria);
    }

    private List<String> codigos() {
        return jdbc.queryForList("select codigo from equipos order by codigo", String.class);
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
     * esquema que {@code TipoServicioCategoriaBloqueoIntegrationTest} (CU-14 S3).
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

    private static EquipoRequest bomba(String codigo, UUID categoriaId) {
        return new EquipoRequest(codigo, "Bomba", categoriaId, null, null, null, Map.of());
    }

    // --- Carreras con la baja de la categoría ---

    /** S3: crear mientras se da de baja la categoría → 409 CATEGORIA_INACTIVA y ningún equipo. */
    @Test
    void crearDuranteLaBajaDeLaCategoriaDa409CategoriaInactivaYNoCreaNada() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> categorias.darDeBaja(categoria),
                crear("B-1", categoria));

        esError(r, "CATEGORIA_INACTIVA", "La categoría está dada de baja.");
        assertThat(categoriaActiva()).isFalse();
        assertThat(codigos()).isEmpty();
    }

    /**
     * S3: dar de baja la categoría mientras se crea un equipo en ella (sin confirmar) → la baja espera, cuenta el equipo
     * y responde 409 CATEGORIA_CON_EQUIPOS; la categoría sigue activa con su equipo.
     */
    @Test
    void bajaDeLaCategoriaDuranteElAltaDeUnEquipoDa409CategoriaConEquipos() throws Exception {
        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> equipos.crear(planta.getId(), bomba("B-1", categoria)),
                delete("/api/categorias/" + categoria));

        esError(r, "CATEGORIA_CON_EQUIPOS", "No se puede dar de baja: la categoría tiene equipos activos.");
        assertThat(categoriaActiva()).isTrue();
        assertThat(codigos()).containsExactly("B-1");
    }

    // --- Espera vencida ---

    /** S3: crear con la categoría bloqueada más de 5 s → 409 CATEGORIA_OCUPADA (mismo mensaje que CU-13). */
    @Test
    void crearConLaCategoriaBloqueadaMasDelTopeDa409CategoriaOcupada() throws Exception {
        CountDownLatch bloqueada = new CountDownLatch(1);
        CountDownLatch soltar = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Future<?> otra = otraTransaccion.submit(() -> tx.executeWithoutResult(estado -> {
            jdbc.queryForObject("select id from categorias where id = ? for update", UUID.class, categoria);
            bloqueada.countDown();
            try {
                soltar.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }));
        try {
            if (!bloqueada.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)) {
                otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                throw new AssertionError("La otra transacción no tomó el bloqueo.");
            }
            long inicio = System.nanoTime();
            MvcResult r = conAdmin(crear("B-1", categoria));
            Duration espera = Duration.ofNanos(System.nanoTime() - inicio);
            assertThat(espera).as("el pedido esperó el bloqueo")
                    .isGreaterThanOrEqualTo(TOPE_DEL_BLOQUEO.minusMillis(100));
            esError(r, "CATEGORIA_OCUPADA",
                    "La categoría está siendo modificada por otra persona. Intenta nuevamente.");
        } finally {
            soltar.countDown();
            otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        }
        assertThat(codigos()).isEmpty();
        assertThat(categoriaActiva()).isTrue();
    }

    // --- Carrera por el código ---

    // --- Editar durante una baja (L5, bloqueante) ---

    private MockHttpServletRequestBuilder editar(UUID id, String codigo) throws Exception {
        Map<String, Object> e = new HashMap<>();
        e.put("codigo", codigo);
        e.put("nombre", "Bomba");
        return put("/api/equipos/" + id).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(e));
    }

    private boolean equipoActivo(UUID id) {
        return jdbc.queryForObject("select activo from equipos where id = ?", Boolean.class, id);
    }

    /**
     * S3: editar durante la baja del equipo y de su categoría (sin confirmar) no reactiva el equipo. El PUT espera al
     * bloqueo de la fila, guarda solo lo que cambió (no {@code activo}) y responde con el estado confirmado.
     */
    @Test
    void editarDuranteLaBajaDelEquipoYDeSuCategoriaNoLoReactiva() throws Exception {
        UUID id = equipos.crear(planta.getId(), bomba("B-1", categoria)).id();

        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> {
            jdbc.update("update equipos set activo = false where id = ?", id);
            categorias.darDeBaja(categoria);
        }, editar(id, "B-1X"));

        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
        assertThat(cuerpo.get("activo").asBoolean()).isFalse();
        assertThat(cuerpo.get("codigo").asString()).isEqualTo("B-1X");
        assertThat(equipoActivo(id)).isFalse();
        assertThat(codigos()).containsExactly("B-1X");
        assertThat(categoriaActiva()).isFalse();
    }

    /**
     * L5: editar durante la baja del propio equipo ({@link EquipoService#darDeBaja}, sin confirmar) no la deshace: el
     * equipo queda dado de baja con los datos editados. El {@code flush} hace que la baja tome el bloqueo de la fila
     * antes del PUT, como pasa cuando el UPDATE de la baja llega primero.
     */
    @Test
    void editarDuranteLaBajaDelEquipoNoLaDeshace() throws Exception {
        UUID id = equipos.crear(planta.getId(), bomba("B-1", categoria)).id();

        MvcResult r = mientrasOtraTransaccionNoConfirma(() -> {
            equipos.darDeBaja(id);
            entityManager.flush();
        }, editar(id, "B-1X"));

        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(r.getResponse().getContentAsString()).get("activo").asBoolean()).isFalse();
        assertThat(equipoActivo(id)).isFalse();
        assertThat(codigos()).containsExactly("B-1X");
        assertThat(categoriaActiva()).isTrue();
    }

    /**
     * Otra transacción crea "B-1" en otra categoría y no confirma. Crear "b-1" no lo ve al verificar el código, así que
     * el índice único decide: el alta espera y, al confirmarse la otra, responde 409 CODIGO_DUPLICADO (no 500).
     * <p>
     * R3-002: que el pedido pase por el índice (y no por la verificación previa) lo prueba la espera que comprueba
     * {@link #mientrasOtraTransaccionNoConfirma}: las categorías son distintas, así que lo único que puede hacer esperar
     * al alta es el índice único sobre la fila sin confirmar; si la verificación previa la hubiera visto, habría
     * respondido enseguida. Con la traducción del índice desactivada este test responde 500 (comprobado). El camino
     * también se prueba sin tiempos con dobles en {@link EquipoServiceTest}.
     */
    @Test
    void crearMientrasOtroAltaConElMismoCodigoNoConfirmaDa409CodigoDuplicado() throws Exception {
        UUID otraCategoria = categorias.crear(new CategoriaRequest("Motores", List.of())).id();

        MvcResult r = mientrasOtraTransaccionNoConfirma(
                () -> equipos.crear(planta.getId(), bomba("B-1", otraCategoria)), crear("b-1", categoria));

        esError(r, "CODIGO_DUPLICADO", "Ya existe un equipo con ese código.");
        assertThat(codigos()).containsExactly("B-1");
    }
}
