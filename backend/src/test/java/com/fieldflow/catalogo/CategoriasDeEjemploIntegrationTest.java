package com.fieldflow.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * CU-13 S3: "El sistema trae categorías de ejemplo, que se pueden editar y dar de baja" (V5). Comparte la base con
 * los demás tests, que no borran las categorías de ejemplo ({@link CategoriasDeEjemplo}). Empieza sin otras
 * categorías y al terminar deja las de ejemplo como en V5.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CategoriasDeEjemploIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String RUTA = "/api/categorias";
    private static final String MAQUINARIA = CategoriasDeEjemplo.MAQUINARIA;
    private static final String CLIMATIZACION = CategoriasDeEjemplo.CLIMATIZACION;

    @Autowired
    MockMvc mvc;
    @Autowired
    UsuarioRepository usuarios;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    private String tokenAdmin;

    @BeforeEach
    void cargarDatos() throws Exception {
        CategoriasDeEjemplo.borrarLasDemas(jdbc);
        CategoriasDeEjemplo.restaurar(jdbc);
        usuarios.deleteAll();
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        MvcResult login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "beto@empresa.com", "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        tokenAdmin = json.readTree(login.getResponse().getContentAsString()).get("token").asString();
    }

    /** Lo que se editó y se dio de baja vuelve a quedar como en V5, para los demás tests. */
    @AfterEach
    void restaurarEjemplos() {
        CategoriasDeEjemplo.restaurar(jdbc);
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private static List<String> opciones(JsonNode atributo) {
        return atributo.get("opciones").valueStream().map(JsonNode::asString).toList();
    }

    @Test
    void lasCategoriasDeEjemploExistenTrasLasMigracionesYSePuedenEditarYDarDeBaja() throws Exception {
        JsonNode lista = leer(conAdmin(get(RUTA)).andExpect(status().isOk()));
        assertThat(lista.get("contenido").valueStream().map(n -> n.get("nombre").asString()).toList())
                .containsExactly("Climatización", "Maquinaria pesada");
        lista.get("contenido").forEach(n -> assertThat(n.get("cantidadEquipos").asLong()).isZero());

        JsonNode maquinaria = leer(conAdmin(get(RUTA + "/" + MAQUINARIA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Maquinaria pesada"))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.atributos[0].nombre").value("Horómetro"))
                .andExpect(jsonPath("$.atributos[0].tipoDato").value("NUMERO"))
                .andExpect(jsonPath("$.atributos[0].unidad").value("h"))
                .andExpect(jsonPath("$.atributos[0].obligatorio").value(true))
                .andExpect(jsonPath("$.atributos[0].posicion").value(1))
                .andExpect(jsonPath("$.atributos[1].nombre").value("Combustible"))
                .andExpect(jsonPath("$.atributos[1].tipoDato").value("LISTA"))
                .andExpect(jsonPath("$.atributos[1].posicion").value(2))
                .andExpect(jsonPath("$.atributos[2].nombre").value("Fecha de fabricación"))
                .andExpect(jsonPath("$.atributos[2].tipoDato").value("FECHA"))
                .andExpect(jsonPath("$.atributos[2].posicion").value(3)));
        assertThat(maquinaria.get("atributos")).hasSize(3);
        assertThat(opciones(maquinaria.get("atributos").get(1))).containsExactly("Diésel", "Nafta", "Eléctrico");

        JsonNode climatizacion = leer(conAdmin(get(RUTA + "/" + CLIMATIZACION)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Climatización"))
                .andExpect(jsonPath("$.atributos[0].nombre").value("Frigorías"))
                .andExpect(jsonPath("$.atributos[0].tipoDato").value("NUMERO"))
                .andExpect(jsonPath("$.atributos[1].nombre").value("Refrigerante"))
                .andExpect(jsonPath("$.atributos[1].tipoDato").value("LISTA"))
                .andExpect(jsonPath("$.atributos[2].nombre").value("Ubicación"))
                .andExpect(jsonPath("$.atributos[2].tipoDato").value("TEXTO")));
        assertThat(climatizacion.get("atributos")).hasSize(3);
        assertThat(opciones(climatizacion.get("atributos").get(1))).hasSizeBetween(2, 20);

        // Se pueden editar (el pedido que arma la pantalla con lo recibido) y dar de baja como cualquier otra.
        Map<String, Object> pedido = json.convertValue(maquinaria, Map.class);
        pedido.put("nombre", "Maquinaria pesada y vial");
        JsonNode editada = leer(conAdmin(put(RUTA + "/" + MAQUINARIA).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(pedido)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Maquinaria pesada y vial")));
        assertThat(editada.get("atributos")).isEqualTo(maquinaria.get("atributos"));
        conAdmin(delete(RUTA + "/" + CLIMATIZACION)).andExpect(status().isNoContent());
        JsonNode despues = leer(conAdmin(get(RUTA)));
        assertThat(despues.get("contenido").valueStream().map(n -> n.get("nombre").asString()).toList())
                .containsExactly("Maquinaria pesada y vial");
    }
}
