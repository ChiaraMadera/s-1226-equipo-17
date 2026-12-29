package com.fieldflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fieldflow.TestcontainersConfiguration;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Criterios de aceptación de CU-05 (issue #5), salvo la asignación (CU-07). TECNICO_CON_OT_ABIERTAS se prueba con OT
 * reales en {@code ordenes.BajaConOtAbiertasIntegrationTest} y {@code ordenes.OrdenBajaBloqueoIntegrationTest}
 * (CU-06 S7).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class TecnicoIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String REGLA = "La contraseña debe tener entre 8 y 72 caracteres, con letras y números.";

    @Autowired
    MockMvc mvc;
    @Autowired
    UsuarioRepository usuarios;
    @Autowired
    PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    private Usuario ana;
    private Usuario beto;
    private Usuario baja;
    private String tokenAdmin;

    @BeforeEach
    void cargarUsuarios() throws Exception {
        usuarios.deleteAll();
        ana = usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO));
        beto = usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        Usuario dado = new Usuario("Dado Baja", "baja@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO);
        dado.darDeBaja();
        baja = usuarios.save(dado);
        tokenAdmin = tokenDe("beto@empresa.com", PASSWORD);
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    private String tokenDe(String email, String password) throws Exception {
        MvcResult r = login(email, password).andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asString();
    }

    private static Map<String, Object> cuerpo(String nombre, String email, String password) {
        Map<String, Object> c = new HashMap<>();
        c.put("nombre", nombre);
        c.put("email", email);
        if (password != null) {
            c.put("password", password);
        }
        return c;
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin));
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido, Map<String, Object> cuerpo) throws Exception {
        return conAdmin(pedido.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private static void esEmailDuplicado(ResultActions r) throws Exception {
        r.andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EMAIL_DUPLICADO"))
                .andExpect(jsonPath("$.mensaje").value("Ya existe un usuario con ese email."));
    }

    private static void esNoEncontrado(ResultActions r) throws Exception {
        r.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("TECNICO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.mensaje").value("El técnico no existe."));
    }

    private static Set<String> campos(JsonNode nodo) {
        return Set.copyOf(nodo.propertyNames());
    }

    // --- Crear ---

    @Test
    void crearDa201ConLocationSinPasswordYElTecnicoPuedeIniciarSesion() throws Exception {
        ResultActions r = conAdmin(post("/api/tecnicos"), cuerpo("Carla Gómez", "Carla@Empresa.com", "clave1234"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Carla Gómez"))
                .andExpect(jsonPath("$.email").value("carla@empresa.com"))
                .andExpect(jsonPath("$.activo").value(true));
        JsonNode creado = leer(r);
        assertThat(campos(creado)).isEqualTo(Set.of("id", "nombre", "email", "activo"));
        String id = creado.get("id").asString();
        r.andExpect(header().string("Location", "/api/tecnicos/" + id));

        login("carla@empresa.com", "clave1234").andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.rol").value("TECNICO"));
        conAdmin(get("/api/tecnicos/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("carla@empresa.com"));
    }

    @Test
    void crearConEmailYaRegistradoConOtrasMayusculasDa409() throws Exception {
        long antes = usuarios.count();
        esEmailDuplicado(conAdmin(post("/api/tecnicos"), cuerpo("Otra Ana", "ANA@Empresa.COM", "clave1234")));
        esEmailDuplicado(conAdmin(post("/api/tecnicos"), cuerpo("Otro Beto", "Beto@empresa.com", "clave1234")));
        assertThat(usuarios.count()).isEqualTo(antes);
    }

    @Test
    void crearConPasswordDe7CaracteresDa400ConCampoPassword() throws Exception {
        long antes = usuarios.count();
        conAdmin(post("/api/tecnicos"), cuerpo("Carla", "carla@empresa.com", "abc1234"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value(REGLA))
                .andExpect(jsonPath("$.campos.password").value(REGLA));
        assertThat(usuarios.count()).isEqualTo(antes);
    }

    @Test
    void crearSinPasswordDa400Obligatoria() throws Exception {
        conAdmin(post("/api/tecnicos"), cuerpo("Carla", "carla@empresa.com", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.password").value("La contraseña es obligatoria."));
    }

    @Test
    void crearConDatosInvalidosDevuelveCadaCampo() throws Exception {
        conAdmin(post("/api/tecnicos"), cuerpo("", "no-es-un-email", "abcdefgh"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.nombre").value("El nombre es obligatorio."))
                .andExpect(jsonPath("$.campos.email").value("El email no es válido."))
                .andExpect(jsonPath("$.campos.password").value(REGLA));
    }

    // --- Consultar y editar ---

    @Test
    void consultarDevuelveElTecnicoAunqueEsteDadoDeBaja() throws Exception {
        JsonNode t = leer(conAdmin(get("/api/tecnicos/" + ana.getId())).andExpect(status().isOk()));
        assertThat(campos(t)).isEqualTo(Set.of("id", "nombre", "email", "activo"));
        assertThat(t.get("nombre").asString()).isEqualTo("Ana Pérez");
        conAdmin(get("/api/tecnicos/" + baja.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
    }

    @Test
    void editarSinPasswordDa200YConservaLaContrasena() throws Exception {
        JsonNode t = leer(conAdmin(put("/api/tecnicos/" + ana.getId()),
                cuerpo("Ana María", "Ana.Maria@empresa.com", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ana.getId().toString()))
                .andExpect(jsonPath("$.nombre").value("Ana María"))
                .andExpect(jsonPath("$.email").value("ana.maria@empresa.com"))
                .andExpect(jsonPath("$.activo").value(true)));
        assertThat(campos(t)).isEqualTo(Set.of("id", "nombre", "email", "activo"));
        login("ana.maria@empresa.com", PASSWORD).andExpect(status().isOk());

        conAdmin(put("/api/tecnicos/" + ana.getId()), cuerpo("Ana María", "ana.maria@empresa.com", ""))
                .andExpect(status().isOk());
        login("ana.maria@empresa.com", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void editarConPasswordNuevaLaCambia() throws Exception {
        conAdmin(put("/api/tecnicos/" + ana.getId()), cuerpo("Ana Pérez", "ana@empresa.com", "nueva1234"))
                .andExpect(status().isOk());
        login("ana@empresa.com", "nueva1234").andExpect(status().isOk());
        login("ana@empresa.com", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
    }

    @Test
    void editarConPasswordInvalidaDa400YNoCambiaNada() throws Exception {
        conAdmin(put("/api/tecnicos/" + ana.getId()), cuerpo("Otro", "otro@empresa.com", "abc1234"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.password").value(REGLA));
        conAdmin(get("/api/tecnicos/" + ana.getId())).andExpect(jsonPath("$.nombre").value("Ana Pérez"));
        login("ana@empresa.com", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void editarConEmailDeOtroUsuarioConOtrasMayusculasDa409() throws Exception {
        esEmailDuplicado(conAdmin(put("/api/tecnicos/" + ana.getId()), cuerpo("Ana", "BETO@empresa.com", null)));
        esEmailDuplicado(conAdmin(put("/api/tecnicos/" + ana.getId()), cuerpo("Ana", "Baja@Empresa.com", null)));
        conAdmin(get("/api/tecnicos/" + ana.getId())).andExpect(jsonPath("$.email").value("ana@empresa.com"))
                .andExpect(jsonPath("$.nombre").value("Ana Pérez"));
    }

    @Test
    void editarConSuPropioEmailEnOtrasMayusculasNoEsDuplicado() throws Exception {
        conAdmin(put("/api/tecnicos/" + ana.getId()), cuerpo("Ana P.", "ANA@empresa.com", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@empresa.com"));
    }

    // --- Dar de baja ---

    @Test
    void darDeBajaDa204DosVecesYElTecnicoYaNoPuedeIniciarSesion() throws Exception {
        login("ana@empresa.com", PASSWORD).andExpect(status().isOk());
        conAdmin(delete("/api/tecnicos/" + ana.getId())).andExpect(status().isNoContent());
        conAdmin(delete("/api/tecnicos/" + ana.getId())).andExpect(status().isNoContent());
        login("ana@empresa.com", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        conAdmin(get("/api/tecnicos/" + ana.getId())).andExpect(jsonPath("$.activo").value(false));
    }

    // --- 404, 401, 403 ---

    /** CU-02 S6 B: un id que no es UUID no es un 500. */
    @Test
    void idQueNoEsUuidDa400ValorInvalido() throws Exception {
        JsonNode r = leer(conAdmin(get("/api/tecnicos/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("El valor no es válido."))
                .andExpect(jsonPath("$.campos.id").value("El valor no es válido.")));
        assertThat(Set.copyOf(r.get("campos").propertyNames())).isEqualTo(Set.of("id"));
    }

    @Test
    void idDeAdministradorOInexistenteDa404EnTodasLasRutas() throws Exception {
        for (UUID id : List.of(beto.getId(), UUID.randomUUID())) {
            esNoEncontrado(conAdmin(get("/api/tecnicos/" + id)));
            esNoEncontrado(conAdmin(put("/api/tecnicos/" + id), cuerpo("X", "x@empresa.com", null)));
            esNoEncontrado(conAdmin(delete("/api/tecnicos/" + id)));
        }
        login("beto@empresa.com", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.nombre").value("Beto Admin"));
    }

    @Test
    void tecnicoConSesionRecibe403EnCualquierRutaDeTecnicos() throws Exception {
        String token = tokenDe("ana@empresa.com", PASSWORD);
        String c = json.writeValueAsString(cuerpo("X", "x@empresa.com", "clave1234"));
        List<MockHttpServletRequestBuilder> pedidos = List.of(
                get("/api/tecnicos"),
                get("/api/tecnicos/" + ana.getId()),
                post("/api/tecnicos").contentType(MediaType.APPLICATION_JSON).content(c),
                put("/api/tecnicos/" + ana.getId()).contentType(MediaType.APPLICATION_JSON).content(c),
                delete("/api/tecnicos/" + ana.getId()));
        for (MockHttpServletRequestBuilder p : pedidos) {
            mvc.perform(p.header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                    .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción."));
        }
        conAdmin(get("/api/tecnicos/" + ana.getId())).andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.nombre").value("Ana Pérez"));
    }

    @Test
    void sinTokenDa401() throws Exception {
        mvc.perform(get("/api/tecnicos")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
    }

    // --- Listar ---

    private List<String> nombres(JsonNode pagina) {
        return pagina.get("contenido").valueStream().map(n -> n.get("nombre").asString()).toList();
    }

    private void crearTecnico(String nombre, String email) {
        usuarios.save(new Usuario(nombre, email, passwordEncoder.encode(PASSWORD), Rol.TECNICO));
    }

    @Test
    void listarPorDefectoMuestraSoloTecnicosActivosOrdenadosPorNombre() throws Exception {
        crearTecnico("Zoe Ruiz", "zr@campo.com");
        crearTecnico("bruno Díaz", "bruno@empresa.com");
        JsonNode p = leer(conAdmin(get("/api/tecnicos")).andExpect(status().isOk()));
        assertThat(campos(p)).isEqualTo(Set.of("contenido", "pagina", "tamano", "totalElementos", "totalPaginas"));
        assertThat(nombres(p)).containsExactly("Ana Pérez", "bruno Díaz", "Zoe Ruiz");
        assertThat(p.get("pagina").asInt()).isZero();
        assertThat(p.get("tamano").asInt()).isEqualTo(20);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(1);
        assertThat(campos(p.get("contenido").get(0))).isEqualTo(Set.of("id", "nombre", "email", "activo"));
    }

    @Test
    void listarConActivoFalseMuestraLosDadosDeBaja() throws Exception {
        JsonNode p = leer(conAdmin(get("/api/tecnicos").param("activo", "false")).andExpect(status().isOk()));
        assertThat(nombres(p)).containsExactly("Dado Baja");
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("activo", "true")))))
                .containsExactly("Ana Pérez");
    }

    @Test
    void listarFiltraPorTextoEnNombreYEmailSinDistinguirMayusculas() throws Exception {
        crearTecnico("Zoe Ruiz", "zr@campo.com");
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("texto", "pÉrEz"))))).containsExactly("Ana Pérez");
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("texto", "CAMPO"))))).containsExactly("Zoe Ruiz");
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("texto", "beto"))))).isEmpty();
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("texto", "%"))))).isEmpty();
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("texto", "_"))))).isEmpty();
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("texto", ""))))).hasSize(2);
        assertThat(nombres(leer(conAdmin(get("/api/tecnicos").param("texto", "baja").param("activo", "false")))))
                .containsExactly("Dado Baja");
    }

    @Test
    void listarPagina() throws Exception {
        crearTecnico("Zoe Ruiz", "zr@campo.com");
        crearTecnico("bruno Díaz", "bruno@empresa.com");
        JsonNode p = leer(conAdmin(get("/api/tecnicos").param("pagina", "1").param("tamano", "2"))
                .andExpect(status().isOk()));
        assertThat(nombres(p)).containsExactly("Zoe Ruiz");
        assertThat(p.get("pagina").asInt()).isEqualTo(1);
        assertThat(p.get("tamano").asInt()).isEqualTo(2);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(2);
        conAdmin(get("/api/tecnicos").param("tamano", "100")).andExpect(status().isOk());
        conAdmin(get("/api/tecnicos").param("tamano", "1")).andExpect(status().isOk());
    }

    @Test
    void parametrosDePaginacionFueraDeRangoDan400Validacion() throws Exception {
        for (String tamano : List.of("0", "101")) {
            conAdmin(get("/api/tecnicos").param("tamano", tamano)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                    .andExpect(jsonPath("$.mensaje").value("El tamaño de página debe estar entre 1 y 100."))
                    .andExpect(jsonPath("$.campos.tamano").value("El tamaño de página debe estar entre 1 y 100."));
        }
        conAdmin(get("/api/tecnicos").param("pagina", "-1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("La página no puede ser negativa."))
                .andExpect(jsonPath("$.campos.pagina").value("La página no puede ser negativa."));
    }

    @Test
    void paginaQueDesbordaElDesplazamientoDa400FueraDeRango() throws Exception {
        conAdmin(get("/api/tecnicos").param("pagina", "100000000").param("tamano", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("La página está fuera de rango."))
                .andExpect(jsonPath("$.campos.pagina").value("La página está fuera de rango."));
    }

    /** Límite aceptado (desplazamiento 2.147.483.600): tiene que llegar a la base y responder vacío, nunca 500. */
    @Test
    void paginaEnElLimiteAceptadoLlegaALaBaseYDevuelveUnaPaginaVacia() throws Exception {
        conAdmin(get("/api/tecnicos").param("pagina", "21474836").param("tamano", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isEmpty())
                .andExpect(jsonPath("$.pagina").value(21474836))
                .andExpect(jsonPath("$.tamano").value(100));
    }
}
