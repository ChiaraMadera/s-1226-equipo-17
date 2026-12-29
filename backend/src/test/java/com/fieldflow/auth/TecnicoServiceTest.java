package com.fieldflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.fieldflow.auth.dto.CrearTecnicoRequest;
import com.fieldflow.auth.dto.EditarTecnicoRequest;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.ordenes.OrdenesAbiertas;

/** CU-05 S3: dos pedidos simultáneos pasan el chequeo previo y la base los frena con usuarios_email_unico. */
class TecnicoServiceTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final TecnicoService servicio = new TecnicoService(usuarios, encoder,
            mock(OrdenesAbiertas.class));

    private static DataIntegrityViolationException violacion(String restriccion) {
        return new DataIntegrityViolationException("could not execute statement",
                new RuntimeException("ERROR: duplicate key value violates unique constraint \"" + restriccion + "\""));
    }

    private static void esEmailDuplicado(Throwable ex) {
        assertThat(ex).isInstanceOf(NegocioException.class);
        NegocioException negocio = (NegocioException) ex;
        assertThat(negocio.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(negocio.getCodigo()).isEqualTo("EMAIL_DUPLICADO");
        assertThat(negocio.getMessage()).isEqualTo("Ya existe un usuario con ese email.");
    }

    @Test
    void crearTraduceElIndiceUnicoDeEmailA409EmailDuplicado() {
        when(encoder.encode(anyString())).thenReturn("hash");
        when(usuarios.saveAndFlush(any(Usuario.class))).thenThrow(violacion("usuarios_email_unico"));

        esEmailDuplicado(catchThrowable(
                () -> servicio.crear(new CrearTecnicoRequest("Ana", "ana@empresa.com", "abc12345"))));
    }

    @Test
    void editarTraduceElIndiceUnicoDeEmailA409EmailDuplicado() {
        Usuario ana = new Usuario("Ana", "ana@empresa.com", "hash", Rol.TECNICO);
        when(usuarios.findById(ana.getId())).thenReturn(Optional.of(ana));
        when(usuarios.saveAndFlush(any(Usuario.class))).thenThrow(violacion("usuarios_email_unico"));

        esEmailDuplicado(catchThrowable(
                () -> servicio.editar(ana.getId(), new EditarTecnicoRequest("Ana", "otra@empresa.com", null))));
    }

    @Test
    void otraViolacionDeIntegridadNoSeTraduce() {
        DataIntegrityViolationException otra = violacion("usuarios_pkey");
        when(encoder.encode(anyString())).thenReturn("hash");
        when(usuarios.saveAndFlush(any(Usuario.class))).thenThrow(otra);

        assertThat(catchThrowable(
                () -> servicio.crear(new CrearTecnicoRequest("Ana", "ana@empresa.com", "abc12345"))))
                .isSameAs(otra);
    }

    @Test
    void editarUnIdInexistenteDa404() {
        UUID id = UUID.randomUUID();
        when(usuarios.findById(id)).thenReturn(Optional.empty());

        Throwable ex = catchThrowable(() -> servicio.editar(id, new EditarTecnicoRequest("Ana", "a@b.com", null)));
        assertThat(ex).isInstanceOf(NegocioException.class);
        assertThat(((NegocioException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(((NegocioException) ex).getCodigo()).isEqualTo("TECNICO_NO_ENCONTRADO");
        assertThat(ex.getMessage()).isEqualTo("El técnico no existe.");
    }
}
