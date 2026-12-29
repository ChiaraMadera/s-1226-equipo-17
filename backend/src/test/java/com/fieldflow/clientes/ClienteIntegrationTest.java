package com.fieldflow.clientes;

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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Criterios de aceptación de CU-02 (issue #2), salvo la consulta de OT de un cliente dado de baja (CU-08).
 * CLIENTE_CON_OT_ABIERTAS se prueba con OT reales en {@code ordenes.BajaConOtAbiertasIntegrationTest} (CU-06 S7).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ClienteIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String RUTA = "/api/clientes";
    private static final Set<String> FORMA_CLIENTE = Set.of("id", "nombre", "email", "telefono", "activo");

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

    @BeforeEach
    void cargarDatos() throws Exception {
        jdbc.update("delete from equipos"); // CU-04: referencian a las sedes
        sedes.deleteAll();
        clientes.deleteAll();
        usuarios.deleteAll();
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO));
        tokenAdmin = tokenDe("beto@empresa.com");
    }

    private String tokenDe(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asString();
    }

    private static Map<String, Object> cuerpo(String nombre, String email, String telefono) {
        Map<String, Object> c = new HashMap<>();
        c.put("nombre", nombre);
        c.put("email", email);
        c.put("telefono", telefono);
        return c;
    }

    private static Map<String, Object> frigosur() {
        return cuerpo("Frigorífico Sur", "compras@frigosur.com", "+54 11 5555-0000");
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

    private static Set<String> campos(JsonNode nodo) {
        return Set.copyOf(nodo.propertyNames());
    }

    private static List<String> nombres(JsonNode pagina) {
        return pagina.get("contenido").valueStream().map(n -> n.get("nombre").asString()).toList();
    }

    private Cliente cliente(String nombre) {
        return clientes.save(new Cliente(nombre, null, null));
    }

    private static void esClienteNoEncontrado(ResultActions r) throws Exception {
        r.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("CLIENTE_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.mensaje").value("El cliente no existe."));
    }

    private void esValidacion(Map<String, Object> pedido, String campo, String mensaje) throws Exception {
        conAdmin(post(RUTA), pedido)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value(mensaje))
                .andExpect(jsonPath("$.campos." + campo).value(mensaje));
        assertThat(clientes.count()).isZero();
    }

    // --- Crear ---

    @Test
    void crearConNombreValidoDa201ConLocationActivoYApareceEnLaLista() throws Exception {
        ResultActions r = conAdmin(post(RUTA), frigosur())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Frigorífico Sur"))
                .andExpect(jsonPath("$.email").value("compras@frigosur.com"))
                .andExpect(jsonPath("$.telefono").value("+54 11 5555-0000"))
                .andExpect(jsonPath("$.activo").value(true));
        JsonNode creado = leer(r);
        assertThat(campos(creado)).isEqualTo(FORMA_CLIENTE);
        String id = creado.get("id").asString();
        r.andExpect(header().string("Location", "/api/clientes/" + id));

        JsonNode lista = leer(conAdmin(get(RUTA)).andExpect(status().isOk()));
        assertThat(nombres(lista)).containsExactly("Frigorífico Sur");
        assertThat(lista.get("contenido").get(0).get("id").asString()).isEqualTo(id);
        conAdmin(get(RUTA + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Frigorífico Sur"));
    }

    @Test
    void crearSoloConNombreDejaEmailYTelefonoEnNull() throws Exception {
        conAdmin(post(RUTA), cuerpo("Sin datos", null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.telefono").doesNotExist());
        conAdmin(post(RUTA), cuerpo("Vacíos", "", ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.telefono").doesNotExist());
    }

    @Test
    void elNombrePuedeRepetirseEntreClientes() throws Exception {
        conAdmin(post(RUTA), frigosur()).andExpect(status().isCreated());
        conAdmin(post(RUTA), frigosur()).andExpect(status().isCreated());
        assertThat(clientes.count()).isEqualTo(2);
    }

    @Test
    void nombreVacioDa400ConCampoNombreYNoGuardaNada() throws Exception {
        esValidacion(cuerpo("", null, null), "nombre", "El nombre es obligatorio.");
        esValidacion(cuerpo("   ", null, null), "nombre", "El nombre es obligatorio.");
    }

    @Test
    void nombreDe161CaracteresDa400ConMensajeDeLargo() throws Exception {
        esValidacion(cuerpo("n".repeat(161), null, null), "nombre", "El nombre no puede superar 160 caracteres.");
    }

    @Test
    void emailSinArrobaDa400() throws Exception {
        esValidacion(cuerpo("Frigorífico Sur", "compras.frigosur.com", null), "email", "El email no es válido.");
    }

    @Test
    void telefonoConLetrasDa400() throws Exception {
        esValidacion(cuerpo("Frigorífico Sur", null, "11-ABCD-0000"), "telefono", "El teléfono no es válido.");
    }

    /** S6 A: se recorta antes de validar; "12345 " tiene 5 caracteres útiles y no se guarda. */
    @Test
    void telefonoCortoConEspacioFinalDa400YNoGuardaNada() throws Exception {
        esValidacion(cuerpo("Frigorífico Sur", null, "12345 "), "telefono", "El teléfono no es válido.");
    }

    // --- Parámetros con tipo inválido (S6 B) ---

    private void esValorInvalido(ResultActions r, String parametro) throws Exception {
        r.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("El valor no es válido."))
                .andExpect(jsonPath("$.campos." + parametro).value("El valor no es válido."));
        assertThat(campos(leer(r).get("campos"))).isEqualTo(Set.of(parametro));
    }

    @Test
    void idQueNoEsUuidDa400ValorInvalido() throws Exception {
        esValorInvalido(conAdmin(get(RUTA + "/abc")), "id");
    }

    @Test
    void activoQueNoEsBooleanoDa400ValorInvalido() throws Exception {
        esValorInvalido(conAdmin(get(RUTA).param("activo", "abc")), "activo");
    }

    // --- 404 ---

    @Test
    void idInexistenteDa404AlConsultarEditarYDarDeBaja() throws Exception {
        UUID inexistente = UUID.randomUUID();
        esClienteNoEncontrado(conAdmin(get(RUTA + "/" + inexistente)));
        esClienteNoEncontrado(conAdmin(put(RUTA + "/" + inexistente), frigosur()));
        esClienteNoEncontrado(conAdmin(delete(RUTA + "/" + inexistente)));
        assertThat(clientes.count()).isZero();
    }

    // --- Consultar y editar ---

    @Test
    void consultarDevuelveLaFormaDelCliente() throws Exception {
        Cliente c = clientes.save(new Cliente("Acme", "contacto@acme.com", "+54 11 4000-0000"));
        JsonNode r = leer(conAdmin(get(RUTA + "/" + c.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(c.getId().toString()))
                .andExpect(jsonPath("$.nombre").value("Acme"))
                .andExpect(jsonPath("$.email").value("contacto@acme.com"))
                .andExpect(jsonPath("$.telefono").value("+54 11 4000-0000"))
                .andExpect(jsonPath("$.activo").value(true)));
        assertThat(campos(r)).isEqualTo(FORMA_CLIENTE);
    }

    @Test
    void editarConDatosValidosDa200ConLosDatosNuevos() throws Exception {
        Cliente c = clientes.save(new Cliente("Acme", "contacto@acme.com", "+54 11 4000-0000"));
        JsonNode r = leer(conAdmin(put(RUTA + "/" + c.getId()), frigosur())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(c.getId().toString()))
                .andExpect(jsonPath("$.nombre").value("Frigorífico Sur"))
                .andExpect(jsonPath("$.email").value("compras@frigosur.com"))
                .andExpect(jsonPath("$.telefono").value("+54 11 5555-0000"))
                .andExpect(jsonPath("$.activo").value(true)));
        assertThat(campos(r)).isEqualTo(FORMA_CLIENTE);
        conAdmin(get(RUTA + "/" + c.getId())).andExpect(jsonPath("$.nombre").value("Frigorífico Sur"))
                .andExpect(jsonPath("$.email").value("compras@frigosur.com"));
    }

    @Test
    void editarReemplazaTodoYLosOpcionalesOmitidosQuedanEnNull() throws Exception {
        Cliente c = clientes.save(new Cliente("Acme", "contacto@acme.com", "+54 11 4000-0000"));
        conAdmin(put(RUTA + "/" + c.getId()), Map.of("nombre", "Acme SA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Acme SA"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.telefono").doesNotExist());
        assertThat(clientes.findById(c.getId())).get().satisfies(g -> {
            assertThat(g.getNombre()).isEqualTo("Acme SA");
            assertThat(g.getEmail()).isNull();
            assertThat(g.getTelefono()).isNull();
        });
    }

    @Test
    void editarConDatosInvalidosDa400YNoCambiaNada() throws Exception {
        Cliente c = clientes.save(new Cliente("Acme", "contacto@acme.com", "+54 11 4000-0000"));
        conAdmin(put(RUTA + "/" + c.getId()), cuerpo("", "sin-arroba", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.nombre").value("El nombre es obligatorio."))
                .andExpect(jsonPath("$.campos.email").value("El email no es válido."))
                .andExpect(jsonPath("$.campos.telefono").value("El teléfono no es válido."));
        conAdmin(get(RUTA + "/" + c.getId())).andExpect(jsonPath("$.nombre").value("Acme"))
                .andExpect(jsonPath("$.email").value("contacto@acme.com"));
    }

    // --- Dar de baja ---

    @Test
    void darDeBajaDa204DosVecesYSoloApareceConActivoFalse() throws Exception {
        Cliente acme = cliente("Acme");
        cliente("Beta");
        conAdmin(delete(RUTA + "/" + acme.getId())).andExpect(status().isNoContent());
        conAdmin(delete(RUTA + "/" + acme.getId())).andExpect(status().isNoContent());

        assertThat(nombres(leer(conAdmin(get(RUTA))))).containsExactly("Beta");
        assertThat(nombres(leer(conAdmin(get(RUTA).param("activo", "true"))))).containsExactly("Beta");
        assertThat(nombres(leer(conAdmin(get(RUTA).param("activo", "false"))))).containsExactly("Acme");
        assertThat(clientes.findById(acme.getId())).get().extracting(Cliente::isActivo).isEqualTo(false);
        conAdmin(get(RUTA + "/" + acme.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
    }

    // --- Listar ---

    @Test
    void listarOrdenaPorNombreSinDistinguirMayusculasConLaFormaPaginada() throws Exception {
        cliente("Zárate SRL");
        cliente("acme");
        cliente("Frigorífico Sur");
        JsonNode p = leer(conAdmin(get(RUTA)).andExpect(status().isOk()));
        assertThat(campos(p)).isEqualTo(Set.of("contenido", "pagina", "tamano", "totalElementos", "totalPaginas"));
        assertThat(nombres(p)).containsExactly("acme", "Frigorífico Sur", "Zárate SRL");
        assertThat(p.get("pagina").asInt()).isZero();
        assertThat(p.get("tamano").asInt()).isEqualTo(20);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(1);
        assertThat(campos(p.get("contenido").get(0))).isEqualTo(FORMA_CLIENTE);
    }

    @Test
    void listarFiltraPorTextoEnElNombreSinDistinguirMayusculas() throws Exception {
        clientesParaBuscar();
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", "fRiGo")))))
                .containsExactly("Frigorífico Norte", "Frigorífico Sur");
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", "SUR"))))).containsExactly("Frigorífico Sur");
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", "acme.com"))))).isEmpty();
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", "%"))))).isEmpty();
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", "_"))))).isEmpty();
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", ""))))).hasSize(3);
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", "baja").param("activo", "false")))))
                .containsExactly("Cliente de Baja");
        assertThat(nombres(leer(conAdmin(get(RUTA).param("texto", "baja"))))).isEmpty();
    }

    private void clientesParaBuscar() {
        clientes.save(new Cliente("Frigorífico Sur", "compras@frigosur.com", null));
        clientes.save(new Cliente("Acme", "contacto@acme.com", null));
        clientes.save(new Cliente("Frigorífico Norte", null, null));
        Cliente baja = new Cliente("Cliente de Baja", null, null);
        baja.darDeBaja();
        clientes.save(baja);
    }

    @Test
    void listarPagina() throws Exception {
        cliente("A");
        cliente("B");
        cliente("C");
        JsonNode p = leer(conAdmin(get(RUTA).param("pagina", "1").param("tamano", "2")).andExpect(status().isOk()));
        assertThat(nombres(p)).containsExactly("C");
        assertThat(p.get("pagina").asInt()).isEqualTo(1);
        assertThat(p.get("tamano").asInt()).isEqualTo(2);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(2);
    }

    @Test
    void parametrosDePaginacionFueraDeRangoDan400Validacion() throws Exception {
        for (String tamano : List.of("0", "101")) {
            conAdmin(get(RUTA).param("tamano", tamano)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                    .andExpect(jsonPath("$.campos.tamano").value("El tamaño de página debe estar entre 1 y 100."));
        }
        conAdmin(get(RUTA).param("pagina", "-1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.pagina").value("La página no puede ser negativa."));
        conAdmin(get(RUTA).param("pagina", "100000000").param("tamano", "100")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.pagina").value("La página está fuera de rango."));
        conAdmin(get(RUTA).param("tamano", "1")).andExpect(status().isOk());
        conAdmin(get(RUTA).param("tamano", "100")).andExpect(status().isOk());
    }

    // --- 401 y 403 ---

    @Test
    void tecnicoConSesionRecibe403EnCualquierRutaDeClientes() throws Exception {
        Cliente c = cliente("Acme");
        String token = tokenDe("ana@empresa.com");
        String cuerpo = json.writeValueAsString(frigosur());
        List<MockHttpServletRequestBuilder> pedidos = List.of(
                get(RUTA),
                post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                get(RUTA + "/" + c.getId()),
                put(RUTA + "/" + c.getId()).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                delete(RUTA + "/" + c.getId()));
        for (MockHttpServletRequestBuilder p : pedidos) {
            mvc.perform(p.header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                    .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción."));
        }
        assertThat(clientes.count()).isEqualTo(1);
        conAdmin(get(RUTA + "/" + c.getId())).andExpect(jsonPath("$.nombre").value("Acme"))
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void sinTokenDa401EnCualquierRutaDeClientes() throws Exception {
        Cliente c = cliente("Acme");
        String cuerpo = json.writeValueAsString(frigosur());
        List<MockHttpServletRequestBuilder> pedidos = List.of(
                get(RUTA),
                post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                get(RUTA + "/" + c.getId()),
                put(RUTA + "/" + c.getId()).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                delete(RUTA + "/" + c.getId()));
        for (MockHttpServletRequestBuilder p : pedidos) {
            mvc.perform(p).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                    .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
        }
        assertThat(clientes.count()).isEqualTo(1);
        conAdmin(get(RUTA + "/" + c.getId())).andExpect(jsonPath("$.activo").value(true));
    }
}
