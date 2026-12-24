package com.fieldflow.auth;

import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.auth.dto.CrearTecnicoRequest;
import com.fieldflow.auth.dto.EditarTecnicoRequest;
import com.fieldflow.auth.dto.TecnicoResponse;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;

/** CU-05: alta, edición, consulta, listado y baja lógica de técnicos (usuarios con rol TECNICO). */
@Service
public class TecnicoService {

    /** Índice único de V1 sobre lower(email). */
    static final String INDICE_EMAIL_UNICO = "usuarios_email_unico";

    private static final Sort POR_NOMBRE = Sort.by(Sort.Order.asc("nombre").ignoreCase(), Sort.Order.asc("id"));

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;

    public TecnicoService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public PaginaResponse<TecnicoResponse> listar(String texto, boolean activo, PaginaRequest pagina) {
        return PaginaResponse.de(usuarios.buscar(Rol.TECNICO, activo, patron(texto), pagina.aPageRequest(POR_NOMBRE)),
                TecnicoResponse::de);
    }

    @Transactional(readOnly = true)
    public TecnicoResponse consultar(UUID id) {
        return TecnicoResponse.de(buscarTecnico(id));
    }

    @Transactional
    public TecnicoResponse crear(CrearTecnicoRequest pedido) {
        String email = Usuario.normalizarEmail(pedido.email());
        if (usuarios.existsByEmailIgnoreCase(email)) {
            throw emailDuplicado();
        }
        Usuario tecnico = new Usuario(pedido.nombre().trim(), email, passwordEncoder.encode(pedido.password()),
                Rol.TECNICO);
        return TecnicoResponse.de(guardar(tecnico));
    }

    @Transactional
    public TecnicoResponse editar(UUID id, EditarTecnicoRequest pedido) {
        Usuario tecnico = buscarTecnico(id);
        String email = Usuario.normalizarEmail(pedido.email());
        if (usuarios.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw emailDuplicado();
        }
        tecnico.actualizarDatos(pedido.nombre().trim(), email);
        if (pedido.cambiaPassword()) {
            tecnico.cambiarPasswordHash(passwordEncoder.encode(pedido.password()));
        }
        return TecnicoResponse.de(guardar(tecnico));
    }

    /** Baja lógica; si ya estaba de baja no cambia nada. El login ya rechaza a los inactivos (CU-01). */
    @Transactional
    public void darDeBaja(UUID id) {
        buscarTecnico(id).darDeBaja();
    }

    private Usuario buscarTecnico(UUID id) {
        return usuarios.findById(id)
                .filter(u -> u.getRol() == Rol.TECNICO)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "TECNICO_NO_ENCONTRADO",
                        "El técnico no existe."));
    }

    /**
     * Guarda y fuerza el INSERT/UPDATE acá: si dos pedidos simultáneos pasaron el chequeo previo, la base los
     * frena con el índice único y se responde 409 EMAIL_DUPLICADO en vez de 500.
     */
    private Usuario guardar(Usuario usuario) {
        try {
            return usuarios.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException ex) {
            if (violaIndiceEmail(ex)) {
                throw emailDuplicado();
            }
            throw ex;
        }
    }

    private static boolean violaIndiceEmail(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains(INDICE_EMAIL_UNICO)) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    private static NegocioException emailDuplicado() {
        return new NegocioException(HttpStatus.CONFLICT, "EMAIL_DUPLICADO", "Ya existe un usuario con ese email.");
    }

    /** Texto en minúsculas con % y _ escapados, para buscar "contiene" sin distinguir mayúsculas. */
    private static String patron(String texto) {
        if (texto == null || texto.isBlank()) {
            return "%";
        }
        String escapado = texto.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escapado + "%";
    }
}
