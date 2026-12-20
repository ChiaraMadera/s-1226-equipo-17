package com.fieldflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.fieldflow.comun.config.FieldflowProperties;

/** S11 D: con un admin inicial que el login rechazaría, la app no arranca. */
class AdminInicialTest {

    private static final String MENSAJE_EMAIL = "ADMIN_INICIAL_EMAIL no es un email válido (formato o más de 160 caracteres).";
    private static final String MENSAJE_PASSWORD = "ADMIN_INICIAL_PASSWORD tiene más de 72 bytes UTF-8.";

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);

    private AdminInicial conAdmin(String email, String password) {
        return conAdmin(email, password, 0L);
    }

    private AdminInicial conAdmin(String email, String password, long usuariosExistentes) {
        when(usuarios.count()).thenReturn(usuariosExistentes);
        when(encoder.encode(any())).thenReturn("hash");
        FieldflowProperties props = new FieldflowProperties(new FieldflowProperties.Cors(List.of()), null, null,
                new FieldflowProperties.AdminInicial(email, "Admin", password));
        return new AdminInicial(usuarios, encoder, props);
    }

    @Test
    void emailMalFormadoImpideArrancar() {
        assertThatThrownBy(() -> conAdmin("no-es-un-email", "admin-123").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(MENSAJE_EMAIL);
        verify(usuarios, never()).save(any());
    }

    @Test
    void emailDeMasDe160CaracteresImpideArrancar() {
        assertThatThrownBy(() -> conAdmin("a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(39), "admin-123").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(MENSAJE_EMAIL);
        verify(usuarios, never()).save(any());
    }

    @Test
    void passwordDeMasDe72BytesUtf8ImpideArrancar() {
        assertThatThrownBy(() -> conAdmin("admin@empresa.com", "ñ".repeat(37)).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(MENSAJE_PASSWORD);
        verify(usuarios, never()).save(any());
    }

    @Test
    void datosValidosCreanElAdmin() {
        conAdmin("Admin@Empresa.com", "ñ".repeat(36)).run(null);

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).save(guardado.capture());
        assertThat(guardado.getValue().getEmail()).isEqualTo("admin@empresa.com");
        assertThat(guardado.getValue().getRol()).isEqualTo(Rol.ADMIN);
    }

    @Test
    void conUsuariosExistentesUnaConfiguracionInvalidaIgualImpideArrancar() {
        assertThatThrownBy(() -> conAdmin("no-es-un-email", "admin-123", 3L).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(MENSAJE_EMAIL);
        verify(usuarios, never()).save(any());
    }

    @Test
    void conUsuariosExistentesUnaConfiguracionValidaNoCreaOtroAdmin() throws Exception {
        conAdmin("admin@empresa.com", "admin-123", 3L).run(null);
        verify(usuarios, never()).save(any());
    }
}
