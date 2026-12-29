package com.fieldflow.ordenes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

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
 * CU-06 S7: dar de baja un cliente, una sede, un equipo o un técnico con OT sin finalizar (estado distinto de
 * FINALIZADA) responde 409 ..._CON_OT_ABIERTAS con el código y el mensaje de su issue (#2, #3, #4, #5) y no cambia
 * nada; con solo OT finalizadas, o sin OT, la baja sigue respondiendo 204. Criterios de aceptación de esos issues que
 * esperaban a las OT, marcados con {@code CA #n:}. Las OT se crean por la API (POST /api/ordenes) y su estado se mueve
 * con SQL, porque iniciar y finalizar una OT son de CU-10 a CU-12.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class BajaConOtAbiertasIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String MAQUINARIA = "0c13a000-0000-4000-8000-000000000001";
    private static final String EJEMPLOS = "'" + MAQUINARIA + "', '0c13a000-0000-4000-8000-000000000002'";
    private static final String HOROMETRO = "0c13b000-0000-4000-8000-000000000101";
    private static final String COMBUSTIBLE = "0c13b000-0000-4000-8000-000000000102";
    /** "Mantenimiento preventivo 250 h" (Maquinaria pesada), de V7. */
    private static final String PREVENTIVO_250 = "0c14a000-0000-4000-8000-000000000001";
    private static final String TIPOS_EJEMPLO = "'0c14a000-0000-4000-8000-000000000001', "
            + "'0c14a000-0000-4000-8000-000000000002', '0c14a000-0000-4000-8000-000000000003'";

    private static final String CLIENTE_CON_OT = "No se puede dar de baja: el cliente tiene OT sin finalizar.";
    private static final String SEDE_CON_OT = "No se puede dar de baja: la sede tiene OT sin finalizar.";
    private static final String EQUIPO_CON_OT = "No se puede dar de baja: el equipo tiene OT sin finalizar.";
    private static final String TECNICO_CON_OT =
            "No se puede dar de baja: el técnico tiene OT sin finalizar. Reasígnalas primero.";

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
    Clock reloj;

    private final ObjectMapper json = new ObjectMapper();

    private String tokenAdmin;
    private Usuario admin;
    private Usuario ana;
    private Usuario beto;
    private Cliente frigorifico;
    private Sede planta;
    private String compresor;

    @BeforeEach
    void cargarDatos() throws Exception {
        borrarDatos();
        usuarios.deleteAll();
        admin = usuarios.save(new Usuario("Luis Gómez", "luis@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.ADMIN));
        ana = usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.TECNICO));
        beto = usuarios.save(new Usuario("Beto Ruiz", "beto@empresa.com", passwordEncoder.encode(PASSWORD),
                Rol.TECNICO));
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "luis@empresa.com", "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        tokenAdmin = json.readTree(r.getResponse().getContentAsString()).get("token").asString();
        frigorifico = clientes.save(new Cliente("Frigorífico Sur", null, null));
        planta = sedes.save(new Sede(frigorifico.getId(), "Planta Quilmes", "Av. Calchaquí 1200", null, null));
        compresor = crearEquipo(planta, "COMP-014");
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

    // --- Pedidos ---

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin));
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
        e.put("atributos", atributos);
        return leer(conAdmin(post("/api/sedes/" + sede.getId() + "/equipos").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(e))).andExpect(status().isCreated())).get("id").asString();
    }

    /** Crea una OT por la API: ASIGNADA con técnico, PENDIENTE sin él. Devuelve su id. */
    private String crearOt(String equipoId, Usuario tecnico) throws Exception {
        Map<String, Object> o = new HashMap<>();
        o.put("equipoId", equipoId);
        o.put("tipoServicioId", PREVENTIVO_250);
        o.put("fechaProgramada", LocalDate.now(reloj).plusDays(30).toString());
        o.put("tecnicoId", tecnico == null ? null : tecnico.getId().toString());
        return leer(conAdmin(post("/api/ordenes").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(o))).andExpect(status().isCreated())).get("id").asString();
    }

    /** Mueve la OT a otro estado (iniciar y finalizar son de CU-10 a CU-12). */
    private void pasarA(String ordenId, EstadoOrden estado) {
        jdbc.update("update ordenes_trabajo set estado = ? where id = ?::uuid", estado.name(), ordenId);
    }

    private boolean activo(String tabla, Object id) {
        return jdbc.queryForObject("select activo from " + tabla + " where id = ?::uuid", Boolean.class,
                id.toString());
    }

    /** 409 con el código y el mensaje exactos, y {@code campos} vacío. */
    private void esConflicto(ResultActions r, String codigo, String mensaje) throws Exception {
        JsonNode cuerpo = leer(r);
        assertThat(r.andReturn().getResponse().getStatus()).as("estado HTTP (cuerpo: %s)", cuerpo).isEqualTo(409);
        assertThat(cuerpo.get("codigo").asString()).isEqualTo(codigo);
        assertThat(cuerpo.get("mensaje").asString()).isEqualTo(mensaje);
        assertThat(cuerpo.get("campos").isObject()).isTrue();
        assertThat(cuerpo.get("campos").isEmpty()).isTrue();
    }

    private ResultActions darDeBaja(String ruta) throws Exception {
        return conAdmin(delete(ruta));
    }

    // --- 409 con OT sin finalizar ---

    /** CA #2: un cliente con una OT Asignada → 409 CLIENTE_CON_OT_ABIERTAS y el cliente sigue activo. */
    @Test
    void clienteConOtAsignadaDa409YSigueActivo() throws Exception {
        crearOt(compresor, ana);

        esConflicto(darDeBaja("/api/clientes/" + frigorifico.getId()), "CLIENTE_CON_OT_ABIERTAS", CLIENTE_CON_OT);
        assertThat(activo("clientes", frigorifico.getId())).isTrue();
        assertThat(leer(conAdmin(get("/api/clientes/" + frigorifico.getId()))).get("activo").asBoolean()).isTrue();
    }

    /** CA #3: una sede con una OT En ejecución → 409 SEDE_CON_OT_ABIERTAS y la sede sigue activa. */
    @Test
    void sedeConOtEnEjecucionDa409YSigueActiva() throws Exception {
        pasarA(crearOt(compresor, ana), EstadoOrden.EN_EJECUCION);

        esConflicto(darDeBaja("/api/sedes/" + planta.getId()), "SEDE_CON_OT_ABIERTAS", SEDE_CON_OT);
        assertThat(activo("sedes", planta.getId())).isTrue();
        assertThat(leer(conAdmin(get("/api/sedes/" + planta.getId()))).get("activo").asBoolean()).isTrue();
    }

    /**
     * CA #4: un equipo con una OT Asignada → 409 EQUIPO_CON_OT_ABIERTAS y el equipo sigue activo; una OT finalizada al
     * lado no cambia el resultado.
     */
    @Test
    void equipoConOtAsignadaDa409YSigueActivo() throws Exception {
        pasarA(crearOt(compresor, ana), EstadoOrden.FINALIZADA);
        crearOt(compresor, ana);

        esConflicto(darDeBaja("/api/equipos/" + compresor), "EQUIPO_CON_OT_ABIERTAS", EQUIPO_CON_OT);
        assertThat(activo("equipos", compresor)).isTrue();
        assertThat(leer(conAdmin(get("/api/equipos/" + compresor))).get("activo").asBoolean()).isTrue();
    }

    /** CA #5: un técnico con una OT Asignada → 409 TECNICO_CON_OT_ABIERTAS; sigue activo y puede iniciar sesión. */
    @Test
    void tecnicoConOtAsignadaDa409YSigueActivo() throws Exception {
        crearOt(compresor, ana);

        esConflicto(darDeBaja("/api/tecnicos/" + ana.getId()), "TECNICO_CON_OT_ABIERTAS", TECNICO_CON_OT);
        assertThat(activo("usuarios", ana.getId())).isTrue();
        assertThat(leer(conAdmin(get("/api/tecnicos/" + ana.getId()))).get("activo").asBoolean()).isTrue();
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "ana@empresa.com", "password", PASSWORD))))
                .andExpect(status().isOk());
    }

    /** #5: "OT Asignadas o En ejecución": una OT En ejecución también impide la baja del técnico. */
    @Test
    void tecnicoConOtEnEjecucionDa409() throws Exception {
        pasarA(crearOt(compresor, ana), EstadoOrden.EN_EJECUCION);

        esConflicto(darDeBaja("/api/tecnicos/" + ana.getId()), "TECNICO_CON_OT_ABIERTAS", TECNICO_CON_OT);
        assertThat(activo("usuarios", ana.getId())).isTrue();
    }

    /** S7: una OT Pendiente (sin técnico) también está sin finalizar: impide la baja del equipo, la sede y el cliente. */
    @Test
    void otPendienteImpideLaBajaDelEquipoLaSedeYElCliente() throws Exception {
        crearOt(compresor, null);

        esConflicto(darDeBaja("/api/equipos/" + compresor), "EQUIPO_CON_OT_ABIERTAS", EQUIPO_CON_OT);
        esConflicto(darDeBaja("/api/sedes/" + planta.getId()), "SEDE_CON_OT_ABIERTAS", SEDE_CON_OT);
        esConflicto(darDeBaja("/api/clientes/" + frigorifico.getId()), "CLIENTE_CON_OT_ABIERTAS", CLIENTE_CON_OT);
        assertThat(activo("equipos", compresor)).isTrue();
        assertThat(activo("sedes", planta.getId())).isTrue();
        assertThat(activo("clientes", frigorifico.getId())).isTrue();
    }

    /** S7: la OT de un equipo de otra sede del mismo cliente impide la baja del cliente, pero no la de esta sede. */
    @Test
    void otDeOtraSedeDelClienteImpideLaBajaDelClienteYNoLaDeEstaSede() throws Exception {
        Sede deposito = sedes.save(new Sede(frigorifico.getId(), "Depósito", "Ruta 2 km 30", null, null));
        crearOt(crearEquipo(deposito, "COMP-020"), ana);

        esConflicto(darDeBaja("/api/clientes/" + frigorifico.getId()), "CLIENTE_CON_OT_ABIERTAS", CLIENTE_CON_OT);
        darDeBaja("/api/equipos/" + compresor).andExpect(status().isNoContent());
        darDeBaja("/api/sedes/" + planta.getId()).andExpect(status().isNoContent());
        assertThat(activo("clientes", frigorifico.getId())).isTrue();
        assertThat(activo("sedes", deposito.getId())).isTrue();
    }

    // --- 204 con solo OT finalizadas o sin OT ---

    /** CA #4 y S7: con solo OT finalizadas, el equipo se da de baja (204) y la OT se conserva. */
    @Test
    void equipoConSoloOtFinalizadasSeDaDeBaja() throws Exception {
        String ot = crearOt(compresor, ana);
        pasarA(ot, EstadoOrden.FINALIZADA);

        darDeBaja("/api/equipos/" + compresor).andExpect(status().isNoContent());
        assertThat(activo("equipos", compresor)).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from ordenes_trabajo where id = ?::uuid", Long.class, ot))
                .isEqualTo(1);
    }

    @Test
    void sedeConSoloOtFinalizadasSeDaDeBaja() throws Exception {
        pasarA(crearOt(compresor, ana), EstadoOrden.FINALIZADA);

        darDeBaja("/api/sedes/" + planta.getId()).andExpect(status().isNoContent());
        assertThat(activo("sedes", planta.getId())).isFalse();
    }

    /** CA #2: un cliente con OT finalizadas se da de baja (204) y deja de aparecer en la lista por defecto. */
    @Test
    void clienteConSoloOtFinalizadasSeDaDeBaja() throws Exception {
        pasarA(crearOt(compresor, ana), EstadoOrden.FINALIZADA);

        darDeBaja("/api/clientes/" + frigorifico.getId()).andExpect(status().isNoContent());
        assertThat(activo("clientes", frigorifico.getId())).isFalse();
        assertThat(leer(conAdmin(get("/api/clientes"))).get("totalElementos").asLong()).isZero();
    }

    /** CA #5: un técnico con solo OT finalizadas se da de baja (204) y ya no puede iniciar sesión. */
    @Test
    void tecnicoConSoloOtFinalizadasSeDaDeBaja() throws Exception {
        pasarA(crearOt(compresor, ana), EstadoOrden.FINALIZADA);

        darDeBaja("/api/tecnicos/" + ana.getId()).andExpect(status().isNoContent());
        assertThat(activo("usuarios", ana.getId())).isFalse();
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "ana@empresa.com", "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    /** S7: las OT abiertas de otros (otro cliente, otra sede, otro equipo, otro técnico) no impiden la baja. */
    @Test
    void lasOtDeOtrosNoImpidenLaBaja() throws Exception {
        Cliente otro = clientes.save(new Cliente("Lácteos Norte", null, null));
        Sede otraSede = sedes.save(new Sede(otro.getId(), "Planta Rafaela", "Bv. Roca 50", null, null));
        crearOt(crearEquipo(otraSede, "COMP-030"), beto);

        darDeBaja("/api/equipos/" + compresor).andExpect(status().isNoContent());
        darDeBaja("/api/sedes/" + planta.getId()).andExpect(status().isNoContent());
        darDeBaja("/api/clientes/" + frigorifico.getId()).andExpect(status().isNoContent());
        darDeBaja("/api/tecnicos/" + ana.getId()).andExpect(status().isNoContent());
        assertThat(activo("equipos", compresor)).isFalse();
        assertThat(activo("sedes", planta.getId())).isFalse();
        assertThat(activo("clientes", frigorifico.getId())).isFalse();
        assertThat(activo("usuarios", ana.getId())).isFalse();
    }

    /** #4: un equipo que ya estaba de baja sigue respondiendo 204 (no se vuelve a mirar sus OT). */
    @Test
    void bajaRepetidaDelEquipoSigueRespondiendo204() throws Exception {
        pasarA(crearOt(compresor, ana), EstadoOrden.FINALIZADA);
        darDeBaja("/api/equipos/" + compresor).andExpect(status().isNoContent());
        darDeBaja("/api/equipos/" + compresor).andExpect(status().isNoContent());
        assertThat(activo("equipos", compresor)).isFalse();
    }

    /**
     * #2 a #5 ("si ya estaba de baja también responde 204"): una entidad ya dada de baja con una OT abierta (datos
     * anteriores a la regla, cargados con SQL) responde 204, sigue de baja y la OT no cambia.
     */
    @Test
    void yaDadosDeBajaConOtAbiertaResponden204() throws Exception {
        String ot = crearOt(compresor, ana);
        jdbc.update("update equipos set activo = false where id = ?::uuid", compresor);
        jdbc.update("update sedes set activo = false where id = ?", planta.getId());
        jdbc.update("update clientes set activo = false where id = ?", frigorifico.getId());
        jdbc.update("update usuarios set activo = false where id = ?", ana.getId());

        darDeBaja("/api/equipos/" + compresor).andExpect(status().isNoContent());
        darDeBaja("/api/sedes/" + planta.getId()).andExpect(status().isNoContent());
        darDeBaja("/api/clientes/" + frigorifico.getId()).andExpect(status().isNoContent());
        darDeBaja("/api/tecnicos/" + ana.getId()).andExpect(status().isNoContent());

        assertThat(activo("equipos", compresor)).isFalse();
        assertThat(activo("sedes", planta.getId())).isFalse();
        assertThat(activo("clientes", frigorifico.getId())).isFalse();
        assertThat(activo("usuarios", ana.getId())).isFalse();
        assertThat(jdbc.queryForObject("select estado from ordenes_trabajo where id = ?::uuid", String.class, ot))
                .isEqualTo("ASIGNADA");
    }

    /** #5: el id de un administrador en /api/tecnicos/{id} → 404 TECNICO_NO_ENCONTRADO y el administrador sigue activo. */
    @Test
    void bajaDeUnAdministradorComoTecnicoDa404() throws Exception {
        ResultActions r = darDeBaja("/api/tecnicos/" + admin.getId());
        JsonNode cuerpo = leer(r);
        assertThat(r.andReturn().getResponse().getStatus()).isEqualTo(404);
        assertThat(cuerpo.get("codigo").asString()).isEqualTo("TECNICO_NO_ENCONTRADO");
        assertThat(cuerpo.get("mensaje").asString()).isEqualTo("El técnico no existe.");
        assertThat(activo("usuarios", admin.getId())).isTrue();
    }
}
