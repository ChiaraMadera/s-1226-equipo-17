package com.fieldflow.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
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
import com.fieldflow.catalogo.dto.AtributoRequest;
import com.fieldflow.catalogo.dto.CategoriaRequest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Hallazgo del ADR 0004: si otra transacción retiene el bloqueo de la categoría más que la espera máxima de
 * {@link CategoriaRepository#buscarParaModificar} (5 s), editar o dar de baja responde 409 CATEGORIA_OCUPADA en lugar
 * de 500 ERROR_INTERNO. Contra Postgres real: una transacción toma el bloqueo (SELECT ... FOR UPDATE) y no lo suelta
 * hasta que el pedido HTTP termina, así que lo retiene más de 5 s. Se usa el tope de producción: cada test tarda unos
 * 5 s. El mensaje no está en el issue #13 (señalado en el PR).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CategoriaBloqueoIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String RUTA = "/api/categorias";
    private static final long ESPERA_SEGUNDOS = 30;
    private static final Duration TOPE_DEL_BLOQUEO = Duration.ofSeconds(5);

    @Autowired
    MockMvc mvc;
    @Autowired
    CategoriaService servicio;
    @Autowired
    UsuarioRepository usuarios;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PlatformTransactionManager transacciones;

    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService hilos = Executors.newSingleThreadExecutor();

    private String tokenAdmin;

    @BeforeEach
    void cargarDatos() throws Exception {
        CategoriasDeEjemplo.borrarLasDemas(jdbc);
        usuarios.deleteAll();
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "beto@empresa.com", "password", PASSWORD))))
                .andReturn();
        tokenAdmin = json.readTree(r.getResponse().getContentAsString()).get("token").asString();
    }

    @AfterEach
    void limpiar() {
        hilos.shutdownNow();
        CategoriasDeEjemplo.borrarLasDemas(jdbc);
    }

    private UUID crearBombas() {
        return servicio.crear(new CategoriaRequest("Bombas",
                List.of(new AtributoRequest(null, "Caudal", "TEXTO", null, null, false)))).id();
    }

    /**
     * Toma el bloqueo de la categoría en otra transacción, hace el pedido mientras lo retiene y lo suelta recién
     * cuando el pedido termina. Devuelve la respuesta y comprueba que el pedido esperó al menos el tope del bloqueo.
     */
    private MvcResult conLaCategoriaBloqueada(UUID id, MockHttpServletRequestBuilder pedido) throws Exception {
        CountDownLatch bloqueada = new CountDownLatch(1);
        CountDownLatch soltar = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Future<?> otra = hilos.submit(() -> tx.executeWithoutResult(estado -> {
            jdbc.queryForObject("select id from categorias where id = ? for update", UUID.class, id);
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
            MvcResult r = mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin)).andReturn();
            assertThat(Duration.ofNanos(System.nanoTime() - inicio)).as("el pedido esperó el bloqueo")
                    .isGreaterThanOrEqualTo(TOPE_DEL_BLOQUEO.minusMillis(100));
            return r;
        } finally {
            soltar.countDown();
            otra.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        }
    }

    private void esCategoriaOcupada(MvcResult r) throws Exception {
        JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
        assertThat(r.getResponse().getStatus()).as("estado HTTP (excepción: %s, cuerpo: %s)",
                r.getResolvedException(), cuerpo).isEqualTo(409);
        assertThat(cuerpo.get("codigo").asString()).isEqualTo("CATEGORIA_OCUPADA");
        assertThat(cuerpo.get("mensaje").asString())
                .isEqualTo("La categoría está siendo modificada por otra persona. Intenta nuevamente.");
        assertThat(cuerpo.get("campos").isObject()).isTrue();
        assertThat(cuerpo.get("campos").isEmpty()).isTrue();
        assertThat(List.copyOf(cuerpo.propertyNames())).containsExactlyInAnyOrder("codigo", "mensaje", "campos");
    }

    private Map<String, Object> filaDe(UUID id) {
        return jdbc.queryForMap("select nombre, activo from categorias where id = ?", id);
    }

    private List<String> datosActivos(UUID id) {
        return jdbc.queryForList("select nombre from atributos_categoria where categoria_id = ? and activo"
                + " order by posicion", String.class, id);
    }

    /** S1/S2: editar con el bloqueo retenido más de 5 s → 409 CATEGORIA_OCUPADA y la categoría no cambia. */
    @Test
    void editarConLaCategoriaBloqueadaMasDelTopeResponde409CategoriaOcupada() throws Exception {
        UUID id = crearBombas();
        String cuerpo = json.writeValueAsString(Map.of("nombre", "Bombas centrífugas", "atributos", List.of()));

        MvcResult r = conLaCategoriaBloqueada(id,
                put(RUTA + "/" + id).contentType(MediaType.APPLICATION_JSON).content(cuerpo));

        esCategoriaOcupada(r);
        assertThat(filaDe(id)).containsEntry("nombre", "Bombas").containsEntry("activo", true);
        assertThat(datosActivos(id)).containsExactly("Caudal");
    }

    /** S1/S2: dar de baja con el bloqueo retenido más de 5 s → 409 CATEGORIA_OCUPADA y la categoría sigue activa. */
    @Test
    void darDeBajaConLaCategoriaBloqueadaMasDelTopeResponde409CategoriaOcupada() throws Exception {
        UUID id = crearBombas();

        MvcResult r = conLaCategoriaBloqueada(id, delete(RUTA + "/" + id));

        esCategoriaOcupada(r);
        assertThat(filaDe(id)).containsEntry("nombre", "Bombas").containsEntry("activo", true);
        assertThat(datosActivos(id)).containsExactly("Caudal");
    }
}
