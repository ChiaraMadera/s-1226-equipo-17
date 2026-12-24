package com.fieldflow.catalogo;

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

import com.fieldflow.catalogo.dto.CategoriaRequest;
import com.fieldflow.catalogo.dto.CategoriaResponse;
import com.fieldflow.catalogo.dto.CategoriaResumenResponse;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;

import jakarta.validation.Valid;

/** CU-13. Solo ADMIN: SeguridadConfig restringe /api/** a ese rol. */
@RestController
@RequestMapping("/api/categorias")
public class CategoriaController {

    private final CategoriaService categorias;

    public CategoriaController(CategoriaService categorias) {
        this.categorias = categorias;
    }

    @GetMapping
    public PaginaResponse<CategoriaResumenResponse> listar(@RequestParam(required = false) String texto,
            @RequestParam(defaultValue = "true") boolean activo, @Valid @ModelAttribute PaginaRequest pagina) {
        return categorias.listar(texto, activo, pagina);
    }

    @GetMapping("/{id}")
    public CategoriaResponse consultar(@PathVariable UUID id) {
        return categorias.consultar(id);
    }

    @PostMapping
    public ResponseEntity<CategoriaResponse> crear(@Valid @RequestBody CategoriaRequest pedido) {
        CategoriaResponse creada = categorias.crear(pedido);
        return ResponseEntity.created(URI.create("/api/categorias/" + creada.id())).body(creada);
    }

    @PutMapping("/{id}")
    public CategoriaResponse editar(@PathVariable UUID id, @Valid @RequestBody CategoriaRequest pedido) {
        return categorias.editar(id, pedido);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> darDeBaja(@PathVariable UUID id) {
        categorias.darDeBaja(id);
        return ResponseEntity.noContent().build();
    }
}
