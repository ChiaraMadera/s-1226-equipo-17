package com.fieldflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fieldflow.TestcontainersConfiguration;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Criterios de aceptación de CU-01 (issue #1). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {
        "fieldflow.admin-inicial.email=Admin.Inicial@Empresa.com",
        "fieldflow.admin-inicial.nombre=Admin Inicial",
        "fieldflow.admin-inicial.password=admin-inicial-123"
})
@AutoConfigureMockMvc
class AuthIntegrationTest {

    private static final String PASSWORD = "secreto-123";

    @Autowired
    MockMvc mvc;
    @Autowired
    UsuarioRepository usuarios;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    JwtEncoder jwtEncoder;

    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void cargarUsuarios() {
        usuarios.deleteAll(usuarios.findAll().stream()
                .filter(u -> !u.getEmail().equals("admin.inicial@empresa.com")).toList());
        usuarios.save(new Usuario("Ana Pérez", "ana@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO));
        usuarios.save(new Usuario("Beto Admin", "beto@empresa.com", passwordEncoder.encode(PASSWORD), Rol.ADMIN));
        Usuario baja = new Usuario("Dado Baja", "baja@empresa.com", passwordEncoder.encode(PASSWORD), Rol.TECNICO);
        baja.darDeBaja();
        usuarios.save(baja);
    }

    private org.springframework.test.web.servlet.ResultActions login(String email, String password) throws Exception {
        String cuerpo = json.writeValueAsString(java.util.Map.of("email", email, "password", password));
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private String tokenDe(String email) throws Exception {
        MvcResult r = login(email, PASSWORD).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asString();
    }

    @Test
    void usuarioActivoConCredencialesCorrectasRecibeTokenExpiracionYDatos() throws Exception {
        Instant antes = Instant.now();
        MvcResult r = login("ana@empresa.com", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.nombre").value("Ana Pérez"))
                .andExpect(jsonPath("$.usuario.email").value("ana@empresa.com"))
                .andExpect(jsonPath("$.usuario.rol").value("TECNICO"))
                .andExpect(jsonPath("$.usuario.id").isNotEmpty())
                .andExpect(jsonPath("$.usuario.password").doesNotExist())
                .andExpect(jsonPath("$.usuario.passwordHash").doesNotExist())
                .andReturn();
        JsonNode cuerpo = json.readTree(r.getResponse().getContentAsString());
        assertThat(cuerpo.get("token").asString()).isNotBlank();
        Instant expira = Instant.parse(cuerpo.get("expiraEn").asString());
        assertThat(expira).isBetween(antes.plus(Duration.ofHours(12)).minusSeconds(5),
                Instant.now().plus(Duration.ofHours(12)).plusSeconds(5));
    }

    @Test
    void emailNoDistingueMayusculas() throws Exception {
        login("ANA@Empresa.COM", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.email").value("ana@empresa.com"));
    }

    @Test
    void emailInexistenteDa401() throws Exception {
        esCredencialesInvalidas(login("nadie@empresa.com", PASSWORD));
    }

    @Test
    void passwordIncorrectaDa401() throws Exception {
        esCredencialesInvalidas(login("ana@empresa.com", "otra-cosa"));
    }

    @Test
    void usuarioDadoDeBajaDa401() throws Exception {
        esCredencialesInvalidas(login("baja@empresa.com", PASSWORD));
    }

    private void esCredencialesInvalidas(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        r.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
                .andExpect(jsonPath("$.mensaje").value("Email o contraseña incorrectos."))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void emailVacioDa400ConMensajeDeObligatorio() throws Exception {
        login("", PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.email").value("El email es obligatorio."));
    }

    @Test
    void emailSoloEspaciosDaElMensajeDeObligatorio() throws Exception {
        login("   ", PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.email").value("El email es obligatorio."));
    }

    /** S11 A: el formato del email se informa aunque la contraseña también falle. */
    @Test
    void emailMalFormadoYPasswordVaciaDevuelvenLosDosCampos() throws Exception {
        login("no-es-un-email", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.email").value("El email no es válido."))
                .andExpect(jsonPath("$.campos.password").value("La contraseña es obligatoria."));
    }

    @Test
    void emailSinFormatoDa400ConMensajeDeInvalido() throws Exception {
        login("no-es-un-email", PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.email").value("El email no es válido."));
    }

    @Test
    void emailDeMasDe160CaracteresDa400() throws Exception {
        login("a".repeat(150) + "@empresa.com", PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.email").value("El email no es válido."));
    }

    @Test
    void passwordVaciaOMayorA72Da400() throws Exception {
        login("ana@empresa.com", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.password").value("La contraseña es obligatoria."));
        login("ana@empresa.com", "x".repeat(73)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.password").value("La contraseña es obligatoria."));
    }

    /** S9 R1-002: BCrypt usa solo 72 bytes; 40 'ñ' son 40 caracteres pero 80 bytes UTF-8. */
    @Test
    void passwordDeMasDe72BytesUtf8Da400NoError500() throws Exception {
        login("ana@empresa.com", "ñ".repeat(40)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.password").value("La contraseña es obligatoria."))
                .andExpect(jsonPath("$.token").doesNotExist());
        login("nadie@empresa.com", "ñ".repeat(40)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.password").value("La contraseña es obligatoria."));
    }

    /** S10 R3-003: 73 caracteres ASCII (73 bytes) los rechaza solo @MaximoBytesUtf8, sin @Size. */
    @Test
    void passwordDe73CaracteresAsciiDa400Validacion() throws Exception {
        login("ana@empresa.com", "a".repeat(73)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.password").value("La contraseña es obligatoria."))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void passwordDe72BytesUtf8EsValida() throws Exception {
        esCredencialesInvalidas(login("ana@empresa.com", "ñ".repeat(36)));
    }

    private org.springframework.test.web.servlet.ResultActions loginConBearer(String bearer, String email,
            String password) throws Exception {
        String cuerpo = json.writeValueAsString(java.util.Map.of("email", email, "password", password));
        return mvc.perform(post("/api/auth/login").header("Authorization", "Bearer " + bearer)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private String tokenVencido() {
        Instant hace = Instant.now().minus(Duration.ofHours(13));
        JwtClaimsSet claims = JwtClaimsSet.builder().subject("x").claim("rol", "TECNICO")
                .issuedAt(hace).expiresAt(hace.plus(Duration.ofHours(12))).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    /** S9 R3-006: el login ignora un token viejo que el navegador todavía manda. */
    @Test
    void loginConBearerVencidoOInvalidoYCredencialesCorrectasDa200() throws Exception {
        loginConBearer(tokenVencido(), "ana@empresa.com", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.usuario.rol").value("TECNICO"));
        loginConBearer("basura", "ana@empresa.com", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void loginConBearerVencidoOInvalidoYCredencialesMalasDa401CredencialesInvalidas() throws Exception {
        esCredencialesInvalidas(loginConBearer(tokenVencido(), "ana@empresa.com", "otra-cosa"));
        esCredencialesInvalidas(loginConBearer("basura", "ana@empresa.com", "otra-cosa"));
    }

    @Test
    void sinTokenUnaRutaProtegidaDa401() throws Exception {
        mvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
    }

    @Test
    void tokenInvalidoOVencidoDa401() throws Exception {
        mvc.perform(get("/api/clientes").header("Authorization", "Bearer basura"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));

        Instant hace = Instant.now().minus(Duration.ofHours(13));
        JwtClaimsSet claims = JwtClaimsSet.builder().subject("x").claim("rol", "ADMIN")
                .issuedAt(hace).expiresAt(hace.plus(Duration.ofHours(12))).build();
        String vencido = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + vencido))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
    }

    /** S11 C: un token firmado pero sin "exp" no vale. */
    @Test
    void tokenSinExpiracionDa401() throws Exception {
        JwtClaimsSet claims = JwtClaimsSet.builder().subject("x").claim("rol", "ADMIN")
                .issuedAt(Instant.now()).build();
        String sinExp = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + sinExp))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
    }

    /** S11 F: un token sin firma (alg "none") no vale aunque no haya vencido. */
    @Test
    void tokenSinFirmaAlgNoneDa401() throws Exception {
        java.util.Base64.Encoder b64 = java.util.Base64.getUrlEncoder().withoutPadding();
        String header = b64.encodeToString("{\"alg\":\"none\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        long exp = Instant.now().plus(Duration.ofHours(1)).getEpochSecond();
        String payload = b64.encodeToString(("{\"sub\":\"x\",\"rol\":\"ADMIN\",\"exp\":" + exp + "}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + header + "." + payload + "."))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").value("Tu sesión no es válida o venció."));
    }

    /** S11 F: las subrutas de /api/mis-ordenes también son solo del técnico. */
    @Test
    void adminEnSubrutaDeTecnicoDa403() throws Exception {
        mvc.perform(get("/api/mis-ordenes/abc").header("Authorization", "Bearer " + tokenDe("beto@empresa.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción."));
    }

    @Test
    void adminEnRutaDeTecnicoDa403() throws Exception {
        mvc.perform(get("/api/mis-ordenes").header("Authorization", "Bearer " + tokenDe("beto@empresa.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción."));
    }

    @Test
    void tecnicoEnRutaDeAdminDa403() throws Exception {
        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + tokenDe("ana@empresa.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción."));
    }

    @Test
    void adminInicialSeCreaDesdeLaConfiguracionYPuedeEntrar() throws Exception {
        login("admin.inicial@empresa.com", "admin-inicial-123").andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.rol").value("ADMIN"))
                .andExpect(jsonPath("$.usuario.nombre").value("Admin Inicial"));
    }
}
