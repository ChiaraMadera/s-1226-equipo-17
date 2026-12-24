package com.fieldflow.clientes;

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

import com.fieldflow.clientes.dto.SedeRequest;
import com.fieldflow.clientes.dto.SedeResponse;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;

import jakarta.validation.Valid;

/** CU-03. Solo ADMIN: SeguridadConfig restringe /api/** a ese rol. */
@RestController
@RequestMapping("/api")
public class SedeController {

    private final SedeService sedes;

    public SedeController(SedeService sedes) {
        this.sedes = sedes;
    }

    @GetMapping("/clientes/{clienteId}/sedes")
    public PaginaResponse<SedeResponse> listar(@PathVariable UUID clienteId,
            @RequestParam(defaultValue = "true") boolean activo, @Valid @ModelAttribute PaginaRequest pagina) {
        return sedes.listar(clienteId, activo, pagina);
    }

    @PostMapping("/clientes/{clienteId}/sedes")
    public ResponseEntity<SedeResponse> crear(@PathVariable UUID clienteId, @Valid @RequestBody SedeRequest pedido) {
        SedeResponse creada = sedes.crear(clienteId, pedido);
        return ResponseEntity.created(URI.create("/api/sedes/" + creada.id())).body(creada);
    }

    @GetMapping("/sedes/{id}")
    public SedeResponse consultar(@PathVariable UUID id) {
        return sedes.consultar(id);
    }

    @PutMapping("/sedes/{id}")
    public SedeResponse editar(@PathVariable UUID id, @Valid @RequestBody SedeRequest pedido) {
        return sedes.editar(id, pedido);
    }

    @DeleteMapping("/sedes/{id}")
    public ResponseEntity<Void> darDeBaja(@PathVariable UUID id) {
        sedes.darDeBaja(id);
        return ResponseEntity.noContent().build();
    }
}
