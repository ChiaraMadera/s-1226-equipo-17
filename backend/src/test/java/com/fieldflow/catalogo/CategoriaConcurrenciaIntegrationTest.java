package com.fieldflow.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fieldflow.TestcontainersConfiguration;
import com.fieldflow.catalogo.dto.AtributoRequest;
import com.fieldflow.catalogo.dto.AtributoResponse;
import com.fieldflow.catalogo.dto.CategoriaRequest;
import com.fieldflow.catalogo.dto.CategoriaResponse;
import com.fieldflow.comun.error.NegocioException;

import jakarta.persistence.EntityManagerFactory;

/**
 * CU-13 S7: lo que solo se ve con la base real y varias transacciones. Dos operaciones sobre la misma categoría
 * corren en dos hilos, cada una en su transacción: la primera hace su cambio y no confirma hasta que la segunda
 * está esperando un bloqueo de la base; así el orden es siempre el mismo. Usa nombres que no chocan con las
 * categorías de ejemplo, que no se tocan.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class CategoriaConcurrenciaIntegrationTest {

    private static final long ESPERA_SEGUNDOS = 15;

    @Autowired
    CategoriaService servicio;
    @Autowired
    CategoriaRepository categorias;
    @Autowired
    PlatformTransactionManager transacciones;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    EntityManagerFactory emf;

    private final ExecutorService hilos = Executors.newFixedThreadPool(2);

    @BeforeEach
    @AfterEach
    void limpiar() {
        CategoriasDeEjemplo.borrarLasDemas(jdbc);
    }

    @AfterEach
    void cerrarHilos() {
        hilos.shutdownNow();
    }

    // --- Pedidos ---

    private static AtributoRequest texto(String nombre) {
        return new AtributoRequest(null, nombre, "TEXTO", null, null, false);
    }

    private static AtributoRequest comoPedido(AtributoResponse a) {
        return new AtributoRequest(a.id(), a.nombre(), a.tipoDato().name(), a.unidad(), a.opciones(), a.obligatorio());
    }

    /** Los datos actuales (con su id) más los nuevos al final. */
    private static CategoriaRequest agregando(CategoriaResponse actual, AtributoRequest... nuevos) {
        List<AtributoRequest> datos = new ArrayList<>(actual.atributos().stream().map(
                CategoriaConcurrenciaIntegrationTest::comoPedido).toList());
        datos.addAll(List.of(nuevos));
        return new CategoriaRequest(actual.nombre(), datos);
    }

    private CategoriaResponse crearConDatos(String nombre, int cantidad) {
        List<AtributoRequest> datos = new ArrayList<>();
        for (int i = 1; i <= cantidad; i++) {
            datos.add(texto("Dato " + i));
        }
        return servicio.crear(new CategoriaRequest(nombre, datos));
    }

    /**
     * Corre {@code primera} en una transacción y, sin confirmarla, lanza {@code segunda} en otro hilo (con su propia
     * transacción). La primera confirma recién cuando la segunda espera un bloqueo de la base (o cuando la segunda
     * termina). Devuelve el resultado de la segunda: el valor o la excepción que lanzó.
     */
    private Future<Object> enDosTransacciones(Runnable primera, Callable<Object> segunda) throws Exception {
        CountDownLatch primeraHecha = new CountDownLatch(1);
        CountDownLatch confirmar = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Future<?> a = hilos.submit(() -> tx.executeWithoutResult(estado -> {
            primera.run();
            primeraHecha.countDown();
            try {
                confirmar.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }));
        if (!primeraHecha.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)) {
            a.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
            throw new AssertionError("La primera operación no terminó.");
        }
        Future<Object> b = hilos.submit(segunda);
        // Si la segunda no llega a bloquearse (termina antes), se confirma igual: lo que importa es el estado final.
        esperarUnBloqueo(b);
        confirmar.countDown();
        a.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        try {
            b.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            // La segunda puede fallar a propósito (por ejemplo, 409): lo revisa cada test.
        }
        return b;
    }

    /** Espera hasta que alguna sesión de la base esté bloqueada esperando a otra (pg_stat_activity). */
    private boolean esperarUnBloqueo(Future<?> segunda) throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(ESPERA_SEGUNDOS);
        while (System.nanoTime() < limite && !segunda.isDone()) {
            Long esperando = jdbc.queryForObject("""
                    select count(*) from pg_stat_activity
                    where datname = current_database() and wait_event_type = 'Lock'
                    """, Long.class);
            if (esperando != null && esperando > 0) {
                return true;
            }
            Thread.sleep(10);
        }
        return false;
    }

    private static Throwable falla(Future<Object> resultado) throws InterruptedException {
        try {
            resultado.get();
            return null;
        } catch (ExecutionException ex) {
            return ex.getCause();
        }
    }

    private List<Map<String, Object>> datosActivos(UUID categoriaId) {
        return jdbc.queryForList("""
                select nombre, posicion from atributos_categoria
                where categoria_id = ? and activo order by posicion
                """, categoriaId);
    }

    private long filasDeDatos(UUID categoriaId) {
        return jdbc.queryForObject("select count(*) from atributos_categoria where categoria_id = ?", Long.class,
                categoriaId);
    }

    /** Ni dos datos activos en la misma posición, ni con el mismo nombre, ni más de 15. */
    private void sinDatosRepetidosNiDeMas(UUID categoriaId) {
        List<Map<String, Object>> activos = datosActivos(categoriaId);
        assertThat(activos).hasSizeLessThanOrEqualTo(CategoriaRequest.MAXIMO_DATOS);
        assertThat(activos.stream().map(d -> d.get("posicion")).toList()).doesNotHaveDuplicates();
        assertThat(activos.stream().map(d -> ((String) d.get("nombre")).toLowerCase(Locale.ROOT)).toList())
                .doesNotHaveDuplicates();
    }

    // --- A: ediciones y bajas concurrentes ---

    /** S7 A: una baja que llega mientras se edita espera a la edición y no se revierte; la edición tampoco se pierde. */
    @Test
    void unaBajaDuranteUnaEdicionNoSeRevierteYLaEdicionNoSePierde() throws Exception {
        UUID id = servicio.crear(new CategoriaRequest("Bombas", List.of(texto("Caudal")))).id();

        Future<Object> baja = enDosTransacciones(
                () -> servicio.editar(id, new CategoriaRequest("Bombas centrífugas", List.of())),
                () -> {
                    servicio.darDeBaja(id);
                    return null;
                });

        assertThat(falla(baja)).isNull();
        CategoriaResponse final_ = servicio.consultar(id);
        assertThat(final_.activo()).isFalse();
        assertThat(final_.nombre()).isEqualTo("Bombas centrífugas");
        assertThat(final_.atributos()).isEmpty();
    }

    /** S7 A: una edición que llega mientras se da de baja espera a la baja y no la revierte. */
    @Test
    void unaEdicionDuranteUnaBajaNoLaRevierte() throws Exception {
        UUID id = servicio.crear(new CategoriaRequest("Bombas", List.of(texto("Caudal")))).id();

        Future<Object> edicion = enDosTransacciones(
                () -> servicio.darDeBaja(id),
                () -> servicio.editar(id, new CategoriaRequest("Bombas centrífugas", List.of(texto("Presión")))));

        assertThat(falla(edicion)).isNull();
        CategoriaResponse final_ = servicio.consultar(id);
        assertThat(final_.activo()).isFalse();
        assertThat(final_.nombre()).isEqualTo("Bombas centrífugas");
        assertThat(final_.atributos()).extracting(AtributoResponse::nombre).containsExactly("Presión");
    }

    /**
     * S7 A: dos ediciones hechas sobre la misma versión agregan cada una un dato distinto. La segunda trabaja sobre
     * lo que guardó la primera: su lista manda (el dato que agregó la primera, que no está en ella, se da de baja).
     */
    @Test
    void dosEdicionesQueAgreganDatosDistintosNoDejanPosicionesNiNombresRepetidosNiMasDe15() throws Exception {
        CategoriaResponse inicial = crearConDatos("Bombas", 14);
        UUID id = inicial.id();

        Future<Object> segunda = enDosTransacciones(
                () -> servicio.editar(id, agregando(inicial, texto("Serie A"))),
                () -> servicio.editar(id, agregando(inicial, texto("Serie B"))));

        assertThat(falla(segunda)).isNull();
        sinDatosRepetidosNiDeMas(id);
        assertThat(datosActivos(id)).hasSize(15);
        assertThat(servicio.consultar(id).atributos()).last().extracting(AtributoResponse::nombre)
                .isEqualTo("Serie B");
    }

    /** S7 A y C: dos ediciones que agregan el mismo dato dejan uno solo (la segunda reutiliza el de la primera). */
    @Test
    void dosEdicionesQueAgreganElMismoDatoDejanUnoSolo() throws Exception {
        CategoriaResponse inicial = crearConDatos("Bombas", 14);
        UUID id = inicial.id();

        Future<Object> segunda = enDosTransacciones(
                () -> servicio.editar(id, agregando(inicial, texto("Serie"))),
                () -> servicio.editar(id, agregando(inicial, texto("SERIE"))));

        assertThat(falla(segunda)).isNull();
        sinDatosRepetidosNiDeMas(id);
        assertThat(datosActivos(id)).hasSize(15);
        assertThat(filasDeDatos(id)).isEqualTo(15);
    }

    /**
     * S7 A: @Version como red de seguridad. Una copia de la categoría leída antes de la baja no puede guardarse
     * encima: falla por versión (ManejadorErrores responde 409 CONFLICTO_VERSION) y la baja queda.
     */
    @Test
    void unaCopiaLeidaAntesDeLaBajaNoPuedeGuardarseEncima() {
        UUID id = servicio.crear(new CategoriaRequest("Bombas", List.of())).id();
        Categoria vieja = categorias.findById(id).orElseThrow();
        servicio.darDeBaja(id);

        assertThatThrownBy(() -> categorias.saveAndFlush(vieja))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(servicio.consultar(id).activo()).isFalse();
    }

    // --- B: crear no consulta antes de insertar ---

    /**
     * S7 B: crear inserta la categoría y sus datos sin buscarlos antes por id (Spring Data la trata como nueva). La
     * única consulta es la del nombre libre. Las estadísticas de Hibernate se encienden solo durante este test.
     */
    @Test
    void crearNoBuscaLaCategoriaNiSusDatosAntesDeInsertarlos() {
        Statistics estadisticas = emf.unwrap(SessionFactory.class).getStatistics();
        estadisticas.clear();
        estadisticas.setStatisticsEnabled(true);
        try {
            servicio.crear(new CategoriaRequest("Bombas", List.of(texto("Caudal"), texto("Presión"))));

            assertThat(estadisticas.getEntityInsertCount()).isEqualTo(3);
            assertThat(estadisticas.getQueryExecutionCount()).isEqualTo(1);
            assertThat(estadisticas.getPrepareStatementCount()).as("1 consulta del nombre + 3 inserts").isEqualTo(4);
        } finally {
            estadisticas.setStatisticsEnabled(false);
            estadisticas.clear();
        }
    }

    // --- D: el índice único de nombre ---

    /**
     * S7 D: dos altas simultáneas con el mismo nombre. La segunda no ve la primera (sin confirmar) en la verificación
     * previa, choca contra categorias_nombre_activo_unico en Postgres y se responde 409 CATEGORIA_DUPLICADA.
     */
    @Test
    void dosAltasSimultaneasConElMismoNombreLaSegundaChocaConElIndiceYDa409() throws Exception {
        Future<Object> segunda = enDosTransacciones(
                () -> servicio.crear(new CategoriaRequest("Bombas", List.of())),
                () -> servicio.crear(new CategoriaRequest("BOMBAS", List.of())));

        Throwable ex = falla(segunda);
        assertThat(ex).isInstanceOf(NegocioException.class);
        NegocioException negocio = (NegocioException) ex;
        assertThat(negocio.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(negocio.getCodigo()).isEqualTo("CATEGORIA_DUPLICADA");
        assertThat(negocio.getMessage()).isEqualTo("Ya existe una categoría con ese nombre.");
        assertThat(jdbc.queryForObject("select count(*) from categorias where lower(nombre) = 'bombas'", Long.class))
                .isEqualTo(1);
    }
}
