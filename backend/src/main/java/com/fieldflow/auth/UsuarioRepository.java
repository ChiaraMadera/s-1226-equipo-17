package com.fieldflow.auth;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

    Optional<Usuario> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);

    /** {@code patron} ya viene en minúsculas, con % y _ escapados con '\' y envuelto en %. */
    @Query("""
            select u from Usuario u
            where u.rol = :rol and u.activo = :activo
              and (lower(u.nombre) like :patron escape '\\' or lower(u.email) like :patron escape '\\')
            """)
    Page<Usuario> buscar(@Param("rol") Rol rol, @Param("activo") boolean activo, @Param("patron") String patron,
            Pageable pagina);

    /**
     * El usuario para dar de baja un técnico (CU-06 S7), con bloqueo de escritura (SELECT ... FOR UPDATE, espera máxima
     * 5 s), como {@code ClienteRepository#buscarParaModificar}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> buscarParaModificar(@Param("id") UUID id);

    /**
     * El usuario para asignarlo como técnico de una OT nueva (CU-06 S7), con bloqueo compartido (SELECT ... FOR SHARE,
     * espera máxima 5 s), como {@code ClienteRepository#buscarParaUsar}.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> buscarParaUsar(@Param("id") UUID id);
}
