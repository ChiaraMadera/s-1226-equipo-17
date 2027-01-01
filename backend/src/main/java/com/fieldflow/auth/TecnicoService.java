package com.fieldflow.auth;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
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
import com.fieldflow.ordenes.OrdenesAbiertas;

/** CU-05: alta, edición, consulta, listado y baja lógica de técnicos (usuarios con rol TECNICO). */
@Service
public class TecnicoService {

    private static final Logger log = LoggerFactory.getLogger(TecnicoService.class);

    /** Índice único de V1 sobre lower(email). */
    static final String INDICE_EMAIL_UNICO = "usuarios_email_unico";

    private static final Sort POR_NOMBRE = Sort.by(Sort.Order.asc("nombre").ignoreCase(), Sort.Order.asc("id"));

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final OrdenesAbiertas ordenesAbiertas;

    public TecnicoService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder,
            OrdenesAbiertas ordenesAbiertas) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.ordenesAbiertas = ordenesAbiertas;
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

    /**
     * Baja lógica; si ya estaba de baja no cambia nada (204). El login ya rechaza a los inactivos (CU-01). Con OT sin
     * finalizar asignadas a él, 409 TECNICO_CON_OT_ABIERTAS (issue #5, propuesta; CU-06 S7) y sigue activo. El usuario
     * se carga bloqueado (FOR UPDATE) antes de contar: una OT que se está creando con este técnico lo tiene con FOR
     * SHARE ({@link #buscarParaUsar}), así que la baja la espera y la cuenta (R4-001).
     */
    @Transactional
    public void darDeBaja(UUID id) {
        Usuario tecnico = bloqueado(() -> usuarios.buscarParaModificar(id), id);
        if (!tecnico.isActivo()) {
            return;
        }
        if (ordenesAbiertas.hayDelTecnico(id)) {
            throw new NegocioException(HttpStatus.CONFLICT, "TECNICO_CON_OT_ABIERTAS",
                    "No se puede dar de baja: el técnico tiene OT sin finalizar. Reasígnalas primero.");
        }
        tecnico.darDeBaja();
    }

    /**
     * El técnico (activo o no) con bloqueo compartido (FOR SHARE) hasta el fin de la transacción, o 404
     * TECNICO_NO_ENCONTRADO si no existe o no es técnico. Para CU-06 S7: {@code OrdenService.crear} lo usa para que una
     * baja simultánea y la OT nueva se esperen. Tiene que llamarse dentro de una transacción.
     */
    public Usuario buscarParaUsar(UUID id) {
        return bloqueado(() -> usuarios.buscarParaUsar(id), id);
    }

    /**
     * Carga la fila con la consulta de bloqueo ({@code buscarParaModificar} o {@code buscarParaUsar}), o 404. Si otra
     * transacción retiene un bloqueo incompatible más de 5 s, Postgres cancela la consulta ("lock timeout") y Spring
     * lanza {@link CannotAcquireLockException}: se responde 409 TECNICO_OCUPADO en lugar de 500, con un WARN en el log
     * (CU-06 S7, decisión L9; el texto copia el de CATEGORIA_OCUPADA y TIPO_SERVICIO_OCUPADO, no está en el issue).
     */
    private Usuario bloqueado(Supplier<Optional<Usuario>> consulta, UUID id) {
        try {
            return consulta.get().filter(TecnicoService::esTecnico).orElseThrow(TecnicoService::tecnicoNoEncontrado);
        } catch (CannotAcquireLockException ex) {
            log.warn("Venció la espera del bloqueo del técnico {}", id, ex);
            throw new NegocioException(HttpStatus.CONFLICT, "TECNICO_OCUPADO",
                    "El técnico está siendo modificado por otra persona. Intenta nuevamente.");
        }
    }

    private Usuario buscarTecnico(UUID id) {
        return usuarios.findById(id).filter(TecnicoService::esTecnico)
                .orElseThrow(TecnicoService::tecnicoNoEncontrado);
    }

    private static boolean esTecnico(Usuario u) {
        return u.getRol() == Rol.TECNICO;
    }

    private static NegocioException tecnicoNoEncontrado() {
        return new NegocioException(HttpStatus.NOT_FOUND, "TECNICO_NO_ENCONTRADO", "El técnico no existe.");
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
