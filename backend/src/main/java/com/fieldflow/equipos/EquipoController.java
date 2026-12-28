package com.fieldflow.equipos;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;
import com.fieldflow.equipos.dto.EquipoRequest;
import com.fieldflow.equipos.dto.EquipoResponse;

import jakarta.validation.Valid;
import jakarta.validation.groups.Default;

/** CU-04. Solo ADMIN: SeguridadConfig restringe /api/** a ese rol. */
@RestController
@RequestMapping("/api")
public class EquipoController {

    private final EquipoService equipos;

    public EquipoController(EquipoService equipos) {
        this.equipos = equipos;
    }

    @GetMapping("/sedes/{sedeId}/equipos")
    public PaginaResponse<EquipoResponse> listar(@PathVariable UUID sedeId,
            @RequestParam(required = false) UUID categoriaId, @RequestParam(required = false) String texto,
            @RequestParam(defaultValue = "true") boolean activo, @Valid @ModelAttribute PaginaRequest pagina) {
        return equipos.listar(sedeId, categoriaId, texto, activo, pagina);
    }

    @PostMapping("/sedes/{sedeId}/equipos")
    public ResponseEntity<EquipoResponse> crear(@PathVariable UUID sedeId,
            @Validated({ Default.class, EquipoRequest.AlCrear.class }) @RequestBody EquipoRequest pedido) {
        EquipoResponse creado = equipos.crear(sedeId, pedido);
        return ResponseEntity.created(URI.create("/api/equipos/" + creado.id())).body(creado);
    }

    @GetMapping("/equipos/{id}")
    public EquipoResponse consultar(@PathVariable UUID id) {
        return equipos.consultar(id);
    }

    @PutMapping("/equipos/{id}")
    public EquipoResponse editar(@PathVariable UUID id, @Valid @RequestBody EquipoRequest pedido) {
        return equipos.editar(id, pedido);
    }

    @DeleteMapping("/equipos/{id}")
    public ResponseEntity<Void> darDeBaja(@PathVariable UUID id) {
        equipos.darDeBaja(id);
        return ResponseEntity.noContent().build();
    }
}
