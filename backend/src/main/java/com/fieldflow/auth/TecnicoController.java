package com.fieldflow.auth;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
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

import com.fieldflow.auth.dto.CrearTecnicoRequest;
import com.fieldflow.auth.dto.EditarTecnicoRequest;
import com.fieldflow.auth.dto.TecnicoResponse;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;

import jakarta.validation.Valid;

/** CU-05. Solo ADMIN: SeguridadConfig restringe /api/** a ese rol. */
@RestController
@RequestMapping("/api/tecnicos")
public class TecnicoController {

    private final TecnicoService tecnicos;

    public TecnicoController(TecnicoService tecnicos) {
        this.tecnicos = tecnicos;
    }

    @GetMapping
    public PaginaResponse<TecnicoResponse> listar(@RequestParam(required = false) String texto,
            @RequestParam(defaultValue = "true") boolean activo, @Valid @ModelAttribute PaginaRequest pagina) {
        return tecnicos.listar(texto, activo, pagina);
    }

    @GetMapping("/{id}")
    public TecnicoResponse consultar(@PathVariable UUID id) {
        return tecnicos.consultar(id);
    }

    @PostMapping
    public ResponseEntity<TecnicoResponse> crear(@Valid @RequestBody CrearTecnicoRequest pedido) {
        TecnicoResponse creado = tecnicos.crear(pedido);
        return ResponseEntity.created(URI.create("/api/tecnicos/" + creado.id())).body(creado);
    }

    @PutMapping("/{id}")
    public TecnicoResponse editar(@PathVariable UUID id, @Valid @RequestBody EditarTecnicoRequest pedido) {
        return tecnicos.editar(id, pedido);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> darDeBaja(@PathVariable UUID id) {
        tecnicos.darDeBaja(id);
        return ResponseEntity.noContent().build();
    }
}
