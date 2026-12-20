package com.fieldflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.fieldflow.auth.dto.LoginRequest;
import com.fieldflow.comun.error.NegocioException;

/** S9 R1-001: los tres casos de 401 cuestan lo mismo (siempre se compara un hash BCrypt). */
class AuthServiceTest {

    private static final String PASSWORD = "secreto-123";

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = spy(new BCryptPasswordEncoder());
    private final AuthService servicio = new AuthService(usuarios, encoder, mock(TokenService.class));

    @Test
    void emailInexistenteIgualComparaContraUnHashBCryptFicticio() {
        when(usuarios.findByEmailIgnoreCase("nadie@empresa.com")).thenReturn(Optional.empty());

        esCredencialesInvalidas(new LoginRequest("nadie@empresa.com", PASSWORD));

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(encoder, times(1)).matches(eq(PASSWORD), hash.capture());
        assertThat(hash.getValue()).startsWith("$2a$10$").hasSize(60);
    }

    @Test
    void usuarioInactivoIgualComparaLaContrasena() {
        Usuario baja = new Usuario("Dado Baja", "baja@empresa.com", encoder.encode(PASSWORD), Rol.TECNICO);
        baja.darDeBaja();
        when(usuarios.findByEmailIgnoreCase("baja@empresa.com")).thenReturn(Optional.of(baja));

        esCredencialesInvalidas(new LoginRequest("baja@empresa.com", PASSWORD));

        verify(encoder, times(1)).matches(eq(PASSWORD), anyString());
    }

    @Test
    void contrasenaIncorrectaComparaUnaSolaVez() {
        Usuario ana = new Usuario("Ana", "ana@empresa.com", encoder.encode(PASSWORD), Rol.TECNICO);
        when(usuarios.findByEmailIgnoreCase("ana@empresa.com")).thenReturn(Optional.of(ana));

        esCredencialesInvalidas(new LoginRequest("ana@empresa.com", "otra-cosa"));

        verify(encoder, times(1)).matches(eq("otra-cosa"), eq(ana.getPasswordHash()));
    }

    private void esCredencialesInvalidas(LoginRequest pedido) {
        NegocioException ex = catchThrowableOfType(NegocioException.class, () -> servicio.login(pedido));
        assertThat(ex).isNotNull();
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(ex.getCodigo()).isEqualTo("CREDENCIALES_INVALIDAS");
        assertThat(ex.getMessage()).isEqualTo("Email o contraseña incorrectos.");
    }
}
