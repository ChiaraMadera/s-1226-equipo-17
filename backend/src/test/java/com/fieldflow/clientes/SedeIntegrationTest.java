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
 * Criterios de aceptación de CU-03 (issue #3). SEDE_CON_OT_ABIERTAS se prueba con OT reales en
 * {@code ordenes.BajaConOtAbiertasIntegrationTest} (CU-06 S7).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SedeIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final Set<String> FORMA_SEDE =
            Set.of("id", "clienteId", "nombre", "direccion", "contactoNombre", "contactoTelefono", "activo");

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

    private Cliente acme;
    private Cliente otro;
    private Cliente inactivo;
    private String tokenAdmin;

    @BeforeEach
    void cargarDatos() throws Exception {
        jdbc.update("delete from equipos"); // CU-04: referencian a las sedes
        sedes.deleteAll();
        clientes.deleteAll();
        usuarios.deleteAll();
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO));
        acme = clientes.save(new Cliente("Acme", "contacto@acme.com", "+54 11 4000-0000"));
        otro = clientes.save(new Cliente("Otro Cliente", null, null));
        Cliente baja = new Cliente("Cliente de Baja", null, null);
        baja.darDeBaja();
        inactivo = clientes.save(baja);
        tokenAdmin = tokenDe("beto@empresa.com");
    }

    private String tokenDe(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asString();
    }

    private static Map<String, Object> cuerpo(String nombre, String direccion, String contactoNombre,
            String contactoTelefono) {
        Map<String, Object> c = new HashMap<>();
        c.put("nombre", nombre);
        c.put("direccion", direccion);
        c.put("contactoNombre", contactoNombre);
        c.put("contactoTelefono", contactoTelefono);
        return c;
    }

    private static Map<String, Object> quilmes() {
        return cuerpo("Planta Quilmes", "Av. Calchaquí 1200, Quilmes", "Marcos Díaz", "+54 11 4444-1111");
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

    private static String rutaSedes(UUID clienteId) {
        return "/api/clientes/" + clienteId + "/sedes";
    }

    private Sede sede(Cliente cliente, String nombre) {
        return sedes.save(new Sede(cliente.getId(), nombre, "Calle " + nombre, null, null));
    }

    private static void esClienteNoEncontrado(ResultActions r) throws Exception {
        r.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("CLIENTE_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.mensaje").value("El cliente no existe."));
    }

    private static void esSedeNoEncontrada(ResultActions r) throws Exception {
        r.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SEDE_NO_ENCONTRADA"))
                .andExpect(jsonPath("$.mensaje").value("La sede no existe."));
    }

    private List<String> nombres(JsonNode pagina) {
        return pagina.get("contenido").valueStream().map(n -> n.get("nombre").asString()).toList();
    }

    // --- Crear ---

    @Test
    void crearEnClienteActivoDa201ConLocationYLaSedeAsociadaAEseCliente() throws Exception {
        ResultActions r = conAdmin(post(rutaSedes(acme.getId())), quilmes())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clienteId").value(acme.getId().toString()))
                .andExpect(jsonPath("$.nombre").value("Planta Quilmes"))
                .andExpect(jsonPath("$.direccion").value("Av. Calchaquí 1200, Quilmes"))
                .andExpect(jsonPath("$.contactoNombre").value("Marcos Díaz"))
                .andExpect(jsonPath("$.contactoTelefono").value("+54 11 4444-1111"))
                .andExpect(jsonPath("$.activo").value(true));
        JsonNode creada = leer(r);
        assertThat(campos(creada)).isEqualTo(FORMA_SEDE);
        String id = creada.get("id").asString();
        r.andExpect(header().string("Location", "/api/sedes/" + id));

        conAdmin(get("/api/sedes/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteId").value(acme.getId().toString()))
                .andExpect(jsonPath("$.nombre").value("Planta Quilmes"));
        assertThat(sedes.findById(UUID.fromString(id))).get().extracting(Sede::getClienteId).isEqualTo(acme.getId());
    }

    @Test
    void crearSoloConNombreYDireccionDejaElContactoVacio() throws Exception {
        conAdmin(post(rutaSedes(acme.getId())), cuerpo("Depósito", "Ruta 2 km 40", null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contactoNombre").doesNotExist())
                .andExpect(jsonPath("$.contactoTelefono").doesNotExist());
        conAdmin(post(rutaSedes(acme.getId())), cuerpo("Oficina", "Calle 1", "", ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contactoNombre").doesNotExist())
                .andExpect(jsonPath("$.contactoTelefono").doesNotExist());
    }

    @Test
    void direccionVaciaDa400ConCampoDireccionYNoGuardaNada() throws Exception {
        conAdmin(post(rutaSedes(acme.getId())), cuerpo("Planta", "", null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("La dirección es obligatoria."))
                .andExpect(jsonPath("$.campos.direccion").value("La dirección es obligatoria."));
        assertThat(sedes.count()).isZero();
    }

    @Test
    void telefonoConLetrasDa400YNoGuardaNada() throws Exception {
        conAdmin(post(rutaSedes(acme.getId())), cuerpo("Planta", "Calle 1", null, "11-ABCD-1111"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("El teléfono de contacto no es válido."))
                .andExpect(jsonPath("$.campos.contactoTelefono").value("El teléfono de contacto no es válido."));
        assertThat(sedes.count()).isZero();
    }

    /** S6 A: se recorta antes de validar; "12345 " tiene 5 caracteres útiles y no se guarda. */
    @Test
    void telefonoCortoConEspacioFinalDa400YNoGuardaNada() throws Exception {
        conAdmin(post(rutaSedes(acme.getId())), cuerpo("Planta", "Calle 1", null, "12345 "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("El teléfono de contacto no es válido."))
                .andExpect(jsonPath("$.campos.contactoTelefono").value("El teléfono de contacto no es válido."));
        assertThat(sedes.count()).isZero();
    }

    @Test
    void crearEnClienteDadoDeBajaDa409ClienteInactivo() throws Exception {
        conAdmin(post(rutaSedes(inactivo.getId())), quilmes())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CLIENTE_INACTIVO"))
                .andExpect(jsonPath("$.mensaje").value("El cliente está dado de baja."));
        assertThat(sedes.count()).isZero();
    }

    // --- 404 ---

    @Test
    void clienteInexistenteDa404AlListarYAlCrear() throws Exception {
        UUID inexistente = UUID.randomUUID();
        esClienteNoEncontrado(conAdmin(get(rutaSedes(inexistente))));
        esClienteNoEncontrado(conAdmin(post(rutaSedes(inexistente)), quilmes()));
        assertThat(sedes.count()).isZero();
    }

    @Test
    void sedeInexistenteDa404AlConsultarEditarYDarDeBaja() throws Exception {
        UUID inexistente = UUID.randomUUID();
        esSedeNoEncontrada(conAdmin(get("/api/sedes/" + inexistente)));
        esSedeNoEncontrada(conAdmin(put("/api/sedes/" + inexistente), quilmes()));
        esSedeNoEncontrada(conAdmin(delete("/api/sedes/" + inexistente)));
        assertThat(sedes.count()).isZero();
    }

    /** S6 B: un id que no es UUID no es un 500. */
    @Test
    void idDeSedeQueNoEsUuidDa400ValorInvalido() throws Exception {
        JsonNode r = leer(conAdmin(get("/api/sedes/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value("El valor no es válido."))
                .andExpect(jsonPath("$.campos.id").value("El valor no es válido.")));
        assertThat(campos(r.get("campos"))).isEqualTo(Set.of("id"));
    }

    // --- Consultar y editar ---

    @Test
    void consultarDevuelveLaFormaDeLaSedeAunqueEsteDadaDeBaja() throws Exception {
        Sede s = sede(acme, "Planta Norte");
        JsonNode r = leer(conAdmin(get("/api/sedes/" + s.getId())).andExpect(status().isOk()));
        assertThat(campos(r)).isEqualTo(FORMA_SEDE);
        assertThat(r.get("activo").asBoolean()).isTrue();

        conAdmin(delete("/api/sedes/" + s.getId())).andExpect(status().isNoContent());
        conAdmin(get("/api/sedes/" + s.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
    }

    @Test
    void editarReemplazaTodosLosCamposYConservaElClienteYElEstado() throws Exception {
        Sede s = sedes.save(new Sede(acme.getId(), "Planta Norte", "Calle 1", "Marcos", "1234567"));
        JsonNode r = leer(conAdmin(put("/api/sedes/" + s.getId()),
                cuerpo("Planta Sur", "Calle 2", null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(s.getId().toString()))
                .andExpect(jsonPath("$.clienteId").value(acme.getId().toString()))
                .andExpect(jsonPath("$.nombre").value("Planta Sur"))
                .andExpect(jsonPath("$.direccion").value("Calle 2"))
                .andExpect(jsonPath("$.contactoNombre").doesNotExist())
                .andExpect(jsonPath("$.contactoTelefono").doesNotExist())
                .andExpect(jsonPath("$.activo").value(true)));
        assertThat(campos(r)).isEqualTo(FORMA_SEDE);
        conAdmin(get("/api/sedes/" + s.getId())).andExpect(jsonPath("$.nombre").value("Planta Sur"))
                .andExpect(jsonPath("$.contactoNombre").doesNotExist());
    }

    @Test
    void editarNoMueveLaSedeAOtroClienteAunqueElCuerpoTraigaClienteId() throws Exception {
        Sede s = sede(acme, "Planta Norte");
        Map<String, Object> c = cuerpo("Planta Norte", "Calle 9", null, null);
        c.put("clienteId", otro.getId().toString());
        conAdmin(put("/api/sedes/" + s.getId()), c).andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteId").value(acme.getId().toString()));
        assertThat(sedes.findById(s.getId())).get().extracting(Sede::getClienteId).isEqualTo(acme.getId());
        assertThat(nombres(leer(conAdmin(get(rutaSedes(otro.getId())))))).isEmpty();
    }

    @Test
    void editarConDatosInvalidosDa400YNoCambiaNada() throws Exception {
        Sede s = sede(acme, "Planta Norte");
        conAdmin(put("/api/sedes/" + s.getId()), cuerpo("", "", null, "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.nombre").value("El nombre es obligatorio."))
                .andExpect(jsonPath("$.campos.direccion").value("La dirección es obligatoria."))
                .andExpect(jsonPath("$.campos.contactoTelefono").value("El teléfono de contacto no es válido."));
        conAdmin(get("/api/sedes/" + s.getId())).andExpect(jsonPath("$.nombre").value("Planta Norte"));
    }

    // --- Listar ---

    @Test
    void listarMuestraSoloLasSedesDelClienteOrdenadasPorNombre() throws Exception {
        sede(acme, "Zárate");
        sede(acme, "almacén");
        sede(acme, "Planta Quilmes");
        sede(otro, "Belgrano");
        JsonNode p = leer(conAdmin(get(rutaSedes(acme.getId()))).andExpect(status().isOk()));
        assertThat(campos(p)).isEqualTo(Set.of("contenido", "pagina", "tamano", "totalElementos", "totalPaginas"));
        assertThat(nombres(p)).containsExactly("almacén", "Planta Quilmes", "Zárate");
        assertThat(p.get("pagina").asInt()).isZero();
        assertThat(p.get("tamano").asInt()).isEqualTo(20);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(1);
        assertThat(campos(p.get("contenido").get(0))).isEqualTo(FORMA_SEDE);
        assertThat(p.get("contenido").valueStream().map(n -> n.get("clienteId").asString()).distinct().toList())
                .containsExactly(acme.getId().toString());
        assertThat(nombres(leer(conAdmin(get(rutaSedes(otro.getId())))))).containsExactly("Belgrano");
    }

    @Test
    void listarDeUnClienteDadoDeBajaFunciona() throws Exception {
        conAdmin(get(rutaSedes(inactivo.getId()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isEmpty());
    }

    @Test
    void darDeBajaDa204DosVecesYLaSedeDejaDeAparecerEnLaListaPorDefecto() throws Exception {
        Sede norte = sede(acme, "Planta Norte");
        sede(acme, "Planta Sur");
        conAdmin(delete("/api/sedes/" + norte.getId())).andExpect(status().isNoContent());
        conAdmin(delete("/api/sedes/" + norte.getId())).andExpect(status().isNoContent());

        assertThat(nombres(leer(conAdmin(get(rutaSedes(acme.getId())))))).containsExactly("Planta Sur");
        assertThat(nombres(leer(conAdmin(get(rutaSedes(acme.getId())).param("activo", "true")))))
                .containsExactly("Planta Sur");
        assertThat(nombres(leer(conAdmin(get(rutaSedes(acme.getId())).param("activo", "false")))))
                .containsExactly("Planta Norte");
        assertThat(sedes.findById(norte.getId())).get().extracting(Sede::isActivo).isEqualTo(false);
    }

    @Test
    void listarPagina() throws Exception {
        sede(acme, "A");
        sede(acme, "B");
        sede(acme, "C");
        JsonNode p = leer(conAdmin(get(rutaSedes(acme.getId())).param("pagina", "1").param("tamano", "2"))
                .andExpect(status().isOk()));
        assertThat(nombres(p)).containsExactly("C");
        assertThat(p.get("pagina").asInt()).isEqualTo(1);
        assertThat(p.get("tamano").asInt()).isEqualTo(2);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(2);
    }

    @Test
    void parametrosDePaginacionFueraDeRangoDan400Validacion() throws Exception {
        String ruta = rutaSedes(acme.getId());
        for (String tamano : List.of("0", "101")) {
            conAdmin(get(ruta).param("tamano", tamano)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                    .andExpect(jsonPath("$.campos.tamano").value("El tamaño de página debe estar entre 1 y 100."));
        }
        conAdmin(get(ruta).param("pagina", "-1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.pagina").value("La página no puede ser negativa."));
        conAdmin(get(ruta).param("pagina", "100000000").param("tamano", "100")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.pagina").value("La página está fuera de rango."));
    }

    // --- 401 y 403 ---

    @Test
    void tecnicoConSesionRecibe403EnCualquierRutaDeSedes() throws Exception {
        Sede s = sede(acme, "Planta Norte");
        String token = tokenDe("ana@empresa.com");
        String c = json.writeValueAsString(quilmes());
        List<MockHttpServletRequestBuilder> pedidos = List.of(
                get(rutaSedes(acme.getId())),
                post(rutaSedes(acme.getId())).contentType(MediaType.APPLICATION_JSON).content(c),
                get("/api/sedes/" + s.getId()),
                put("/api/sedes/" + s.getId()).contentType(MediaType.APPLICATION_JSON).content(c),
                delete("/api/sedes/" + s.getId()));
        for (MockHttpServletRequestBuilder p : pedidos) {
            mvc.perform(p.header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                    .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción."));
        }
        assertThat(sedes.count()).isEqualTo(1);
        conAdmin(get("/api/sedes/" + s.getId())).andExpect(jsonPath("$.nombre").value("Planta Norte"))
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void sinTokenDa401() throws Exception {
        Sede s = sede(acme, "Planta Norte");
        for (MockHttpServletRequestBuilder p : List.of(get(rutaSedes(acme.getId())), get("/api/sedes/" + s.getId()))) {
            mvc.perform(p).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                    .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
        }
    }
}
