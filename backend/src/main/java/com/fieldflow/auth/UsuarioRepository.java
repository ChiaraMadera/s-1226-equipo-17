package com.fieldflow.auth;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
