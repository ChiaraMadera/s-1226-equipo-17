package com.fieldflow.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
 * Criterios de aceptación de CU-13 (issue #13) y reglas de edición de la lista de datos. Los que dependen de
 * equipos (CATEGORIA_CON_EQUIPOS, cantidadEquipos con equipos, valores guardados en equipos) se prueban con los
 * equipos de CU-04 en {@code com.fieldflow.equipos.EquipoIntegrationTest} y
 * {@code EquipoCategoriaBloqueoIntegrationTest}; "no se ofrece al crear equipos" es de la pantalla. Quedan fuera los
 * de OT (CU-14: checklist y fotos mínimas). Las categorías de ejemplo se prueban en
 * {@link CategoriasDeEjemploIntegrationTest}. Acá cada test empieza sin otras categorías y con las de ejemplo
 * apartadas (de baja, sin borrarlas); al terminar se restauran ({@link CategoriasDeEjemplo}).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CategoriaIntegrationTest {

    private static final String PASSWORD = "secreto-123";
    private static final String RUTA = "/api/categorias";
    private static final Set<String> FORMA_CATEGORIA = Set.of("id", "nombre", "activo", "atributos");
    private static final Set<String> FORMA_ATRIBUTO =
            Set.of("id", "nombre", "tipoDato", "unidad", "opciones", "obligatorio", "posicion");
    private static final Set<String> FORMA_ELEMENTO_LISTA = Set.of("id", "nombre", "activo", "cantidadEquipos");
    private static final List<String> COMBUSTIBLES = List.of("Diésel", "Nafta", "Eléctrico");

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
        CategoriasDeEjemplo.apartar(jdbc);
        usuarios.deleteAll();
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO));
        tokenAdmin = tokenDe("beto@empresa.com");
    }

    @AfterEach
    void restaurarEjemplos() {
        CategoriasDeEjemplo.borrarLasDemas(jdbc);
        CategoriasDeEjemplo.restaurar(jdbc);
    }

    private String tokenDe(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asString();
    }

    // --- Cuerpos ---

    private static Map<String, Object> dato(Object id, String nombre, String tipo, String unidad,
            List<String> opciones, Boolean obligatorio) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", id);
        d.put("nombre", nombre);
        d.put("tipoDato", tipo);
        d.put("unidad", unidad);
        d.put("opciones", opciones);
        d.put("obligatorio", obligatorio);
        return d;
    }

    private static Map<String, Object> horometro() {
        return dato(null, "Horómetro", "NUMERO", "h", null, true);
    }

    private static Map<String, Object> combustible() {
        return dato(null, "Combustible", "LISTA", null, COMBUSTIBLES, false);
    }

    private static Map<String, Object> texto(String nombre) {
        return dato(null, nombre, "TEXTO", null, null, false);
    }

    @SafeVarargs
    private static Map<String, Object> categoria(String nombre, Map<String, Object>... datos) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("nombre", nombre);
        c.put("atributos", Arrays.asList(datos));
        return c;
    }

    // --- Pedidos ---

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", "Bearer " + tokenAdmin));
    }

    private ResultActions conAdmin(MockHttpServletRequestBuilder pedido, Object cuerpo) throws Exception {
        return conAdmin(pedido.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private JsonNode crear(Map<String, Object> cuerpo) throws Exception {
        return leer(conAdmin(post(RUTA), cuerpo).andExpect(status().isCreated()));
    }

    private JsonNode consultar(String id) throws Exception {
        return leer(conAdmin(get(RUTA + "/" + id)).andExpect(status().isOk()));
    }

    private static Set<String> campos(JsonNode nodo) {
        return Set.copyOf(nodo.propertyNames());
    }

    private static List<String> nombres(JsonNode nodos) {
        return nodos.valueStream().map(n -> n.get("nombre").asString()).toList();
    }

    private static List<String> nombresEnLista(JsonNode pagina) {
        return nombres(pagina.get("contenido"));
    }

    /** Los nombres de la página sin las categorías de ejemplo (apartadas: aparecen con activo=false). */
    private static List<String> nombresEnListaSinEjemplos(JsonNode pagina) {
        return pagina.get("contenido").valueStream()
                .filter(n -> !CategoriasDeEjemplo.esDeEjemplo(n.get("id").asString()))
                .map(n -> n.get("nombre").asString()).toList();
    }

    private static List<Integer> posiciones(JsonNode categoria) {
        return categoria.get("atributos").valueStream().map(n -> n.get("posicion").asInt()).toList();
    }

    private static String idDe(JsonNode categoria, int indice) {
        return categoria.get("atributos").get(indice).get("id").asString();
    }

    /** El dato tal como se manda al editar: el que se recibió, sin posición. */
    private Map<String, Object> comoPedido(JsonNode atributo) {
        Map<String, Object> d = json.convertValue(atributo, Map.class);
        d.remove("posicion");
        return d;
    }

    /** Sin contar las categorías de ejemplo. */
    private long cantidadCategorias() {
        return jdbc.queryForObject("select count(*) from categorias where id not in (" + CategoriasDeEjemplo.IDS
                + ")", Long.class);
    }

    /** Filas de datos de la categoría, también las dadas de baja. */
    private long filasDeDatos(String categoriaId) {
        return jdbc.queryForObject("select count(*) from atributos_categoria where categoria_id = ?::uuid",
                Long.class, categoriaId);
    }

    private void esValidacion(Map<String, Object> pedido, String campo, String mensaje) throws Exception {
        ResultActions r = conAdmin(post(RUTA), pedido)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.mensaje").value(mensaje))
                .andExpect(jsonPath("$.campos['" + campo + "']").value(mensaje));
        assertThat(campos(leer(r).get("campos"))).isEqualTo(Set.of(campo));
        assertThat(cantidadCategorias()).isZero();
    }

    private static void esCategoriaNoEncontrada(ResultActions r) throws Exception {
        r.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_NO_ENCONTRADA"))
                .andExpect(jsonPath("$.mensaje").value("La categoría no existe."));
    }

    private static void esDuplicada(ResultActions r) throws Exception {
        r.andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_DUPLICADA"))
                .andExpect(jsonPath("$.mensaje").value("Ya existe una categoría con ese nombre."));
    }

    // --- Crear ---

    /** CA: nombre válido → 201 con la categoría activa y sin datos. */
    @Test
    void crearConNombreValidoDa201ActivaSinDatosYConLocation() throws Exception {
        ResultActions r = conAdmin(post(RUTA), Map.of("nombre", "Bombas"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Bombas"))
                .andExpect(jsonPath("$.activo").value(true));
        JsonNode creada = leer(r);
        assertThat(campos(creada)).isEqualTo(FORMA_CATEGORIA);
        assertThat(creada.get("atributos").isArray()).isTrue();
        assertThat(creada.get("atributos")).isEmpty();
        String id = creada.get("id").asString();
        r.andExpect(header().string("Location", "/api/categorias/" + id));

        JsonNode consultada = consultar(id);
        assertThat(consultada).isEqualTo(creada);
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA))))).containsExactly("Bombas");
    }

    /** CA: dos datos válidos → 201 con los dos, con posicion 1 y 2 según el orden enviado. */
    @Test
    void crearConDosDatosDa201ConPosicion1Y2SegunElOrdenEnviado() throws Exception {
        JsonNode creada = leer(conAdmin(post(RUTA), categoria(" Maquinaria pesada ", horometro(), combustible()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Maquinaria pesada"))
                .andExpect(jsonPath("$.atributos[0].nombre").value("Horómetro"))
                .andExpect(jsonPath("$.atributos[0].tipoDato").value("NUMERO"))
                .andExpect(jsonPath("$.atributos[0].unidad").value("h"))
                .andExpect(jsonPath("$.atributos[0].obligatorio").value(true))
                .andExpect(jsonPath("$.atributos[0].posicion").value(1))
                .andExpect(jsonPath("$.atributos[1].nombre").value("Combustible"))
                .andExpect(jsonPath("$.atributos[1].tipoDato").value("LISTA"))
                .andExpect(jsonPath("$.atributos[1].obligatorio").value(false))
                .andExpect(jsonPath("$.atributos[1].posicion").value(2)));
        JsonNode atributos = creada.get("atributos");
        assertThat(atributos).hasSize(2);
        assertThat(campos(atributos.get(0))).isEqualTo(FORMA_ATRIBUTO);
        assertThat(campos(atributos.get(1))).isEqualTo(FORMA_ATRIBUTO);
        assertThat(atributos.get(0).get("opciones").isNull()).isTrue();
        assertThat(atributos.get(1).get("unidad").isNull()).isTrue();
        assertThat(atributos.get(1).get("opciones").valueStream().map(JsonNode::asString).toList())
                .isEqualTo(COMBUSTIBLES);
        assertThat(UUID.fromString(idDe(creada, 0))).isNotEqualTo(UUID.fromString(idDe(creada, 1)));

        assertThat(consultar(creada.get("id").asString())).isEqualTo(creada);
    }

    @Test
    void elOrdenEnviadoEsElOrdenDeLosDatos() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", combustible(), texto("Ubicación"), horometro()));
        assertThat(nombres(creada.get("atributos"))).containsExactly("Combustible", "Ubicación", "Horómetro");
        assertThat(posiciones(creada)).containsExactly(1, 2, 3);
    }

    /** CA: nombre usado por una categoría activa (aunque con otras mayúsculas) → 409 CATEGORIA_DUPLICADA. */
    @Test
    void nombreDeOtraCategoriaActivaSinDistinguirMayusculasDa409AlCrear() throws Exception {
        crear(categoria("Maquinaria pesada"));
        esDuplicada(conAdmin(post(RUTA), categoria("MAQUINARIA PESADA")));
        esDuplicada(conAdmin(post(RUTA), categoria("  maquinaria pesada ")));
        assertThat(cantidadCategorias()).isEqualTo(1);
    }

    @Test
    void nombreDeOtraCategoriaActivaDa409AlEditarYNoCambiaNada() throws Exception {
        crear(categoria("Maquinaria pesada"));
        JsonNode bombas = crear(categoria("Bombas", texto("Caudal")));
        String id = bombas.get("id").asString();
        esDuplicada(conAdmin(put(RUTA + "/" + id), categoria("maquinaria PESADA")));
        assertThat(consultar(id)).isEqualTo(bombas);
    }

    @Test
    void editarConSuPropioNombreConOtrasMayusculasDa200() throws Exception {
        String id = crear(categoria("Bombas")).get("id").asString();
        conAdmin(put(RUTA + "/" + id), categoria("BOMBAS")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("BOMBAS"));
    }

    @Test
    void elNombreDeUnaCategoriaDadaDeBajaSePuedeUsar() throws Exception {
        String id = crear(categoria("Bombas")).get("id").asString();
        conAdmin(delete(RUTA + "/" + id)).andExpect(status().isNoContent());
        conAdmin(post(RUTA), categoria("bombas")).andExpect(status().isCreated());
        assertThat(cantidadCategorias()).isEqualTo(2);
    }

    // --- 400 ---

    /** CA: nombre vacío → 400 con campos.nombre "El nombre es obligatorio.". */
    @Test
    void nombreVacioDa400ConCampoNombreYNoGuardaNada() throws Exception {
        esValidacion(categoria(""), "nombre", "El nombre es obligatorio.");
        esValidacion(categoria("   "), "nombre", "El nombre es obligatorio.");
        esValidacion(new LinkedHashMap<>(), "nombre", "El nombre es obligatorio.");
    }

    @Test
    void nombreDe81CaracteresDa400() throws Exception {
        esValidacion(categoria("n".repeat(81)), "nombre", "El nombre no puede superar 80 caracteres.");
    }

    /** CA: LISTA con una sola opción → 400 con atributos[n].opciones y el mensaje de la tabla. */
    @Test
    void listaConUnaSolaOpcionDa400EnAtributosNOpciones() throws Exception {
        esValidacion(categoria("Maquinaria pesada", horometro(),
                dato(null, "Combustible", "LISTA", null, List.of("Diésel"), false)),
                "atributos[1].opciones",
                "Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.");
    }

    /** CA: TEXTO con opciones → 400 "Solo las listas llevan opciones.". */
    @Test
    void textoConOpcionesDa400() throws Exception {
        esValidacion(categoria("Climatización", dato(null, "Ubicación", "TEXTO", null, List.of("A", "B"), false)),
                "atributos[0].opciones", "Solo las listas llevan opciones.");
    }

    /** CA: unidad con tipo FECHA → 400 "La unidad solo aplica a datos numéricos.". */
    @Test
    void unidadConTipoFechaDa400() throws Exception {
        esValidacion(categoria("Maquinaria pesada", dato(null, "Fabricación", "FECHA", "h", null, false)),
                "atributos[0].unidad", "La unidad solo aplica a datos numéricos.");
    }

    /** CA: dos datos con el mismo nombre → 400 "Hay dos datos con el mismo nombre.". */
    @Test
    void dosDatosConElMismoNombreDa400() throws Exception {
        esValidacion(categoria("Maquinaria pesada", horometro(), texto("HORÓMETRO")),
                "atributos[1].nombre", "Hay dos datos con el mismo nombre.");
    }

    /** CA: 16 datos → 400 "Una categoría admite hasta 15 datos.". */
    @Test
    void dieciseisDatosDa400YQuinceSeAceptan() throws Exception {
        List<Map<String, Object>> datos = new ArrayList<>();
        for (int i = 1; i <= 16; i++) {
            datos.add(texto("Dato " + i));
        }
        Map<String, Object> pedido = new LinkedHashMap<>();
        pedido.put("nombre", "Bombas");
        pedido.put("atributos", datos);
        esValidacion(pedido, "atributos", "Una categoría admite hasta 15 datos.");

        pedido.put("atributos", datos.subList(0, 15));
        JsonNode creada = crear(pedido);
        assertThat(creada.get("atributos")).hasSize(15);
    }

    @Test
    void tipoDatoDesconocidoDa400EnSuCampo() throws Exception {
        esValidacion(categoria("Bombas", dato(null, "Color", "COLOR", null, null, false)),
                "atributos[0].tipoDato", "El tipo de dato no es válido.");
    }

    @Test
    void obligatorioAusenteDa400EnSuCampo() throws Exception {
        esValidacion(categoria("Bombas", dato(null, "Color", "TEXTO", null, null, null)),
                "atributos[0].obligatorio", "Indica si el dato es obligatorio.");
    }

    @Test
    void unidadNumericaDe21CaracteresDa400() throws Exception {
        esValidacion(categoria("Bombas", dato(null, "Caudal", "NUMERO", "u".repeat(21), null, true)),
                "atributos[0].unidad", "La unidad no puede superar 20 caracteres.");
    }

    @Test
    void nombreDelDatoVacioDa400() throws Exception {
        esValidacion(categoria("Bombas", texto(" ")), "atributos[0].nombre", "El nombre del dato es obligatorio.");
    }

    /** Mensajes que no están en el issue (señalados en el PR). */
    @Test
    void datoNuloOIdRepetidoDan400EnSuPosicion() throws Exception {
        esValidacion(categoria("Bombas", texto("Caudal"), null), "atributos[1]", "El dato no puede estar vacío.");
        UUID id = UUID.randomUUID();
        esValidacion(categoria("Bombas", dato(id, "Uno", "TEXTO", null, null, true),
                dato(id, "Dos", "TEXTO", null, null, true)), "atributos[1].id", "Hay dos datos con el mismo id.");
    }

    @Test
    void editarConDatosInvalidosDa400YNoCambiaNada() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro()));
        String id = creada.get("id").asString();
        conAdmin(put(RUTA + "/" + id), categoria("", dato(null, "Combustible", "LISTA", null, null, false)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.nombre").value("El nombre es obligatorio."))
                .andExpect(jsonPath("$.campos['atributos[0].opciones']").value(
                        "Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres."));
        assertThat(consultar(id)).isEqualTo(creada);
    }

    // --- Editar: cómo se aplica la lista de datos ---

    /** CA: editar agregando un dato sin id → 200 y el dato aparece al final. */
    @Test
    void editarAgregandoUnDatoSinIdLoPoneAlFinal() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro(), combustible()));
        String id = creada.get("id").asString();
        Map<String, Object> pedido = categoria("Maquinaria pesada", comoPedido(creada.get("atributos").get(0)),
                comoPedido(creada.get("atributos").get(1)), dato(null, "Fecha de fabricación", "FECHA", null,
                        null, false));

        JsonNode editada = leer(conAdmin(put(RUTA + "/" + id), pedido).andExpect(status().isOk()));
        assertThat(nombres(editada.get("atributos")))
                .containsExactly("Horómetro", "Combustible", "Fecha de fabricación");
        assertThat(posiciones(editada)).containsExactly(1, 2, 3);
        assertThat(idDe(editada, 0)).isEqualTo(idDe(creada, 0));
        assertThat(idDe(editada, 1)).isEqualTo(idDe(creada, 1));
        assertThat(campos(editada)).isEqualTo(FORMA_CATEGORIA);
        assertThat(consultar(id)).isEqualTo(editada);
    }

    /**
     * CA: editar sin un dato → 200 y el dato deja de aparecer. Se da de baja (sigue guardado, inactivo): así los
     * valores que guarden los equipos (CU-04) se conservan.
     */
    @Test
    void editarSinUnDatoLoDaDeBajaYDejaDeAparecer() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro(), combustible(), texto("Ubicación")));
        String id = creada.get("id").asString();
        String combustibleId = idDe(creada, 1);
        Map<String, Object> pedido = categoria("Maquinaria pesada", comoPedido(creada.get("atributos").get(0)),
                comoPedido(creada.get("atributos").get(2)));

        JsonNode editada = leer(conAdmin(put(RUTA + "/" + id), pedido).andExpect(status().isOk()));
        assertThat(nombres(editada.get("atributos"))).containsExactly("Horómetro", "Ubicación");
        assertThat(posiciones(editada)).containsExactly(1, 2);
        assertThat(nombres(consultar(id).get("atributos"))).containsExactly("Horómetro", "Ubicación");
        assertThat(jdbc.queryForObject("select activo from atributos_categoria where id = ?::uuid", Boolean.class,
                combustibleId)).isFalse();
        assertThat(jdbc.queryForObject("select opciones::text from atributos_categoria where id = ?::uuid",
                String.class, combustibleId)).contains("Diésel");
    }

    @Test
    void editarSinAtributosDaDeBajaTodosLosDatos() throws Exception {
        String id = crear(categoria("Maquinaria pesada", horometro(), combustible())).get("id").asString();
        conAdmin(put(RUTA + "/" + id), Map.of("nombre", "Maquinaria pesada")).andExpect(status().isOk())
                .andExpect(jsonPath("$.atributos").isEmpty());
        assertThat(jdbc.queryForObject("select count(*) from atributos_categoria where activo and categoria_id = ?::uuid",
                Long.class, id)).isZero();
        assertThat(filasDeDatos(id)).isEqualTo(2);
    }

    /** Un elemento con id modifica ese dato (nombre, unidad, opciones, obligatorio) y el orden es el de la lista. */
    @Test
    void editarModificaCadaDatoPorSuIdYReordenaSegunLaLista() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro(), combustible()));
        String id = creada.get("id").asString();
        String horometroId = idDe(creada, 0);
        String combustibleId = idDe(creada, 1);
        Map<String, Object> pedido = categoria("Maquinaria pesada SA",
                dato(combustibleId, "Tipo de combustible", "LISTA", null, List.of("Diésel", "GNC"), true),
                dato(horometroId, "Horas de uso", "NUMERO", "horas", null, false));

        JsonNode editada = leer(conAdmin(put(RUTA + "/" + id), pedido).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Maquinaria pesada SA"))
                .andExpect(jsonPath("$.atributos[0].id").value(combustibleId))
                .andExpect(jsonPath("$.atributos[0].nombre").value("Tipo de combustible"))
                .andExpect(jsonPath("$.atributos[0].obligatorio").value(true))
                .andExpect(jsonPath("$.atributos[0].opciones[0]").value("Diésel"))
                .andExpect(jsonPath("$.atributos[0].opciones[1]").value("GNC"))
                .andExpect(jsonPath("$.atributos[0].posicion").value(1))
                .andExpect(jsonPath("$.atributos[1].id").value(horometroId))
                .andExpect(jsonPath("$.atributos[1].nombre").value("Horas de uso"))
                .andExpect(jsonPath("$.atributos[1].unidad").value("horas"))
                .andExpect(jsonPath("$.atributos[1].obligatorio").value(false))
                .andExpect(jsonPath("$.atributos[1].posicion").value(2)));
        assertThat(editada.get("atributos").get(0).get("opciones")).hasSize(2);
        assertThat(consultar(id)).isEqualTo(editada);
        assertThat(filasDeDatos(id)).isEqualTo(2);
    }

    @Test
    void unDatoNuevoPuedeUsarElNombreDeUnoQueSeQuitaEnLaMismaEdicion() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", texto("Ubicación")));
        String id = creada.get("id").asString();
        JsonNode editada = leer(conAdmin(put(RUTA + "/" + id),
                categoria("Maquinaria pesada", dato(null, "Ubicación", "LISTA", null, List.of("Norte", "Sur"), true)))
                .andExpect(status().isOk()));
        assertThat(idDe(editada, 0)).isNotEqualTo(idDe(creada, 0));
        assertThat(editada.get("atributos").get(0).get("tipoDato").asString()).isEqualTo("LISTA");
        assertThat(filasDeDatos(id)).isEqualTo(2);
    }

    /** Decisión de diseño (el issue no lo dice): el id de un dato quitado de esta categoría lo vuelve a activar. */
    @Test
    void elIdDeUnDatoQuitadoDeEstaCategoriaLoVuelveAActivar() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro(), combustible()));
        String id = creada.get("id").asString();
        Map<String, Object> combustible = comoPedido(creada.get("atributos").get(1));
        conAdmin(put(RUTA + "/" + id), categoria("Maquinaria pesada", comoPedido(creada.get("atributos").get(0))))
                .andExpect(status().isOk());

        JsonNode editada = leer(conAdmin(put(RUTA + "/" + id), categoria("Maquinaria pesada", combustible,
                comoPedido(creada.get("atributos").get(0)))).andExpect(status().isOk()));
        assertThat(nombres(editada.get("atributos"))).containsExactly("Combustible", "Horómetro");
        assertThat(idDe(editada, 0)).isEqualTo(idDe(creada, 1));
        assertThat(posiciones(editada)).containsExactly(1, 2);
    }

    /**
     * S7 C: reintentar el mismo PUT (por ejemplo, tras perder la respuesta) deja la categoría igual: el dato nuevo
     * sin id se reconoce por nombre y tipo, no se crea otro ni queda uno de baja.
     */
    @Test
    void repetirElMismoPutDejaLaCategoriaIgualConLosMismosIds() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro()));
        String id = creada.get("id").asString();
        Map<String, Object> pedido = categoria("Maquinaria pesada", comoPedido(creada.get("atributos").get(0)),
                texto("Ubicación"), combustible());

        JsonNode primera = leer(conAdmin(put(RUTA + "/" + id), pedido).andExpect(status().isOk()));
        JsonNode segunda = leer(conAdmin(put(RUTA + "/" + id), pedido).andExpect(status().isOk()));

        assertThat(segunda).isEqualTo(primera);
        assertThat(nombres(segunda.get("atributos"))).containsExactly("Horómetro", "Ubicación", "Combustible");
        assertThat(filasDeDatos(id)).isEqualTo(3);
        assertThat(consultar(id)).isEqualTo(primera);
    }

    /**
     * S7 C: un dato sin id con el nombre (sin distinguir mayúsculas) y el tipo de uno que se había quitado reutiliza
     * ese dato: conserva su id, vuelve a estar activo y toma posición, unidad, opciones y obligatorio del pedido.
     */
    @Test
    void unDatoSinIdConNombreYTipoDeUnoQuitadoLoReutilizaYLoReactiva() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro(), combustible()));
        String id = creada.get("id").asString();
        String horometroId = idDe(creada, 0);
        Map<String, Object> combustible = comoPedido(creada.get("atributos").get(1));
        conAdmin(put(RUTA + "/" + id), categoria("Maquinaria pesada", combustible)).andExpect(status().isOk());

        JsonNode editada = leer(conAdmin(put(RUTA + "/" + id), categoria("Maquinaria pesada", combustible,
                dato(null, "HORÓMETRO", "NUMERO", "horas", null, false))).andExpect(status().isOk()));

        assertThat(idDe(editada, 1)).isEqualTo(horometroId);
        assertThat(editada.get("atributos").get(1).get("nombre").asString()).isEqualTo("HORÓMETRO");
        assertThat(editada.get("atributos").get(1).get("unidad").asString()).isEqualTo("horas");
        assertThat(editada.get("atributos").get(1).get("obligatorio").asBoolean()).isFalse();
        assertThat(posiciones(editada)).containsExactly(1, 2);
        assertThat(filasDeDatos(id)).isEqualTo(2);
    }

    /** S7 C: un dato que el pedido referencia por su id no se reutiliza para un dato nuevo con su nombre anterior. */
    @Test
    void unDatoReferenciadoPorIdNoSeReutilizaParaOtroNuevoConSuNombre() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", texto("Ubicación")));
        String id = creada.get("id").asString();
        String ubicacionId = idDe(creada, 0);

        JsonNode editada = leer(conAdmin(put(RUTA + "/" + id), categoria("Maquinaria pesada",
                dato(ubicacionId, "Sector", "TEXTO", null, null, false), texto("Ubicación")))
                .andExpect(status().isOk()));

        assertThat(nombres(editada.get("atributos"))).containsExactly("Sector", "Ubicación");
        assertThat(idDe(editada, 0)).isEqualTo(ubicacionId);
        assertThat(idDe(editada, 1)).isNotEqualTo(ubicacionId);
        assertThat(filasDeDatos(id)).isEqualTo(2);
    }

    /** CA: cambiar el tipo de un dato ya creado → 409 ATRIBUTO_TIPO_NO_EDITABLE. */
    @Test
    void cambiarElTipoDeUnDatoYaCreadoDa409YNoCambiaNada() throws Exception {
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro(), combustible()));
        String id = creada.get("id").asString();
        Map<String, Object> pedido = categoria("Otro nombre", texto("Nuevo"),
                dato(idDe(creada, 0), "Horómetro", "TEXTO", null, null, true));

        conAdmin(put(RUTA + "/" + id), pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ATRIBUTO_TIPO_NO_EDITABLE"))
                .andExpect(jsonPath("$.mensaje").value("No se puede cambiar el tipo de un dato ya creado."));
        assertThat(consultar(id)).isEqualTo(creada);
        assertThat(filasDeDatos(id)).isEqualTo(2);
    }

    /** CA: id de un dato de otra categoría → 404 ATRIBUTO_NO_ENCONTRADO con el id en el mensaje. */
    @Test
    void idDeUnDatoDeOtraCategoriaDa404YNoCambiaNada() throws Exception {
        JsonNode otra = crear(categoria("Climatización", texto("Ubicación")));
        JsonNode creada = crear(categoria("Maquinaria pesada", horometro()));
        String id = creada.get("id").asString();
        String ajeno = idDe(otra, 0);

        conAdmin(put(RUTA + "/" + id), categoria("Maquinaria pesada", comoPedido(creada.get("atributos").get(0)),
                dato(ajeno, "Ubicación", "TEXTO", null, null, false)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ATRIBUTO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.mensaje").value("El dato " + ajeno + " no pertenece a esta categoría."));
        assertThat(consultar(id)).isEqualTo(creada);
        assertThat(consultar(otra.get("id").asString())).isEqualTo(otra);
    }

    @Test
    void idDeDatoInexistenteDa404ConElIdEnElMensaje() throws Exception {
        String id = crear(categoria("Maquinaria pesada")).get("id").asString();
        UUID inexistente = UUID.randomUUID();
        conAdmin(put(RUTA + "/" + id), categoria("Maquinaria pesada",
                dato(inexistente, "Horómetro", "NUMERO", null, null, true)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("ATRIBUTO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.mensaje").value("El dato " + inexistente + " no pertenece a esta categoría."));
    }

    // --- Dar de baja ---

    /** CA: sin equipos activos → 204 y deja de aparecer en la lista por defecto. Repetir también da 204. */
    @Test
    void darDeBajaDa204DosVecesYSoloApareceConActivoFalse() throws Exception {
        String maquinaria = crear(categoria("Maquinaria pesada", horometro())).get("id").asString();
        crear(categoria("Bombas"));
        conAdmin(delete(RUTA + "/" + maquinaria)).andExpect(status().isNoContent());
        conAdmin(delete(RUTA + "/" + maquinaria)).andExpect(status().isNoContent());

        assertThat(nombresEnLista(leer(conAdmin(get(RUTA))))).containsExactly("Bombas");
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("activo", "true"))))).containsExactly("Bombas");
        assertThat(nombresEnListaSinEjemplos(leer(conAdmin(get(RUTA).param("activo", "false")))))
                .containsExactly("Maquinaria pesada");
        conAdmin(get(RUTA + "/" + maquinaria)).andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.atributos[0].nombre").value("Horómetro"));
    }

    // --- Listar ---

    /** S4: sin equipos, cantidadEquipos es 0 (con equipos: EquipoIntegrationTest, CU-04 S3). */
    @Test
    void listarOrdenaPorNombreConLaFormaPaginadaYCantidadEquiposCero() throws Exception {
        crear(categoria("Refrigeración", texto("Ubicación")));
        crear(categoria("ascensores"));
        crear(categoria("Bombas"));
        JsonNode p = leer(conAdmin(get(RUTA)).andExpect(status().isOk()));
        assertThat(campos(p)).isEqualTo(Set.of("contenido", "pagina", "tamano", "totalElementos", "totalPaginas"));
        assertThat(nombresEnLista(p)).containsExactly("ascensores", "Bombas", "Refrigeración");
        assertThat(p.get("pagina").asInt()).isZero();
        assertThat(p.get("tamano").asInt()).isEqualTo(20);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(1);
        for (JsonNode elemento : p.get("contenido")) {
            assertThat(campos(elemento)).isEqualTo(FORMA_ELEMENTO_LISTA);
            assertThat(elemento.get("cantidadEquipos").asLong()).isZero();
            assertThat(elemento.get("activo").asBoolean()).isTrue();
        }
    }

    @Test
    void listarFiltraPorTextoEnElNombreSinDistinguirMayusculas() throws Exception {
        crear(categoria("Refrigeración comercial"));
        crear(categoria("Refrigeración industrial"));
        crear(categoria("Bombas"));
        String baja = crear(categoria("Refrigeración vieja")).get("id").asString();
        conAdmin(delete(RUTA + "/" + baja)).andExpect(status().isNoContent());

        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("texto", "rEfRiG")))))
                .containsExactly("Refrigeración comercial", "Refrigeración industrial");
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("texto", "BOMBA"))))).containsExactly("Bombas");
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("texto", "%"))))).isEmpty();
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("texto", "_"))))).isEmpty();
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("texto", ""))))).hasSize(3);
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("texto", "vieja").param("activo", "false")))))
                .containsExactly("Refrigeración vieja");
        assertThat(nombresEnLista(leer(conAdmin(get(RUTA).param("texto", "vieja"))))).isEmpty();
    }

    @Test
    void listarPagina() throws Exception {
        crear(categoria("A"));
        crear(categoria("B"));
        crear(categoria("C"));
        JsonNode p = leer(conAdmin(get(RUTA).param("pagina", "1").param("tamano", "2")).andExpect(status().isOk()));
        assertThat(nombresEnLista(p)).containsExactly("C");
        assertThat(p.get("pagina").asInt()).isEqualTo(1);
        assertThat(p.get("tamano").asInt()).isEqualTo(2);
        assertThat(p.get("totalElementos").asLong()).isEqualTo(3);
        assertThat(p.get("totalPaginas").asInt()).isEqualTo(2);
    }

    @Test
    void parametrosDePaginacionFueraDeRangoDan400Validacion() throws Exception {
        conAdmin(get(RUTA).param("tamano", "101")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.tamano").value("El tamaño de página debe estar entre 1 y 100."));
        conAdmin(get(RUTA).param("pagina", "-1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.pagina").value("La página no puede ser negativa."));
    }

    // --- 404 y parámetros inválidos ---

    @Test
    void idInexistenteDa404AlConsultarEditarYDarDeBaja() throws Exception {
        UUID inexistente = UUID.randomUUID();
        esCategoriaNoEncontrada(conAdmin(get(RUTA + "/" + inexistente)));
        esCategoriaNoEncontrada(conAdmin(put(RUTA + "/" + inexistente), categoria("Bombas")));
        esCategoriaNoEncontrada(conAdmin(delete(RUTA + "/" + inexistente)));
        assertThat(cantidadCategorias()).isZero();
    }

    @Test
    void idQueNoEsUuidDa400ValorInvalido() throws Exception {
        conAdmin(get(RUTA + "/abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.id").value("El valor no es válido."));
    }

    // --- 401 y 403 ---

    private List<MockHttpServletRequestBuilder> todasLasRutas(String id) throws Exception {
        String cuerpo = json.writeValueAsString(categoria("Otra", horometro()));
        return List.of(
                get(RUTA),
                post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                get(RUTA + "/" + id),
                put(RUTA + "/" + id).contentType(MediaType.APPLICATION_JSON).content(cuerpo),
                delete(RUTA + "/" + id));
    }

    /** CA: un técnico con sesión recibe 403 SIN_PERMISO en cualquier ruta de categorías. */
    @Test
    void tecnicoConSesionRecibe403EnCualquierRutaDeCategorias() throws Exception {
        JsonNode creada = crear(categoria("Bombas"));
        String token = tokenDe("ana@empresa.com");
        for (MockHttpServletRequestBuilder p : todasLasRutas(creada.get("id").asString())) {
            mvc.perform(p.header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                    .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción."));
        }
        assertThat(cantidadCategorias()).isEqualTo(1);
        assertThat(consultar(creada.get("id").asString())).isEqualTo(creada);
    }

    @Test
    void sinTokenDa401EnCualquierRutaDeCategorias() throws Exception {
        JsonNode creada = crear(categoria("Bombas"));
        for (MockHttpServletRequestBuilder p : todasLasRutas(creada.get("id").asString())) {
            mvc.perform(p).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                    .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
        }
        assertThat(cantidadCategorias()).isEqualTo(1);
        assertThat(consultar(creada.get("id").asString())).isEqualTo(creada);
    }
}
