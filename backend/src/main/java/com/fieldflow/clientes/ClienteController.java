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

import com.fieldflow.clientes.dto.ClienteRequest;
import com.fieldflow.clientes.dto.ClienteResponse;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;

import jakarta.validation.Valid;

/** CU-02. Solo ADMIN: SeguridadConfig restringe /api/** a ese rol. */
@RestController
@RequestMapping("/api/clientes")
public class ClienteController {

    private final ClienteService clientes;

    public ClienteController(ClienteService clientes) {
        this.clientes = clientes;
    }

    @GetMapping
    public PaginaResponse<ClienteResponse> listar(@RequestParam(required = false) String texto,
            @RequestParam(defaultValue = "true") boolean activo, @Valid @ModelAttribute PaginaRequest pagina) {
        return clientes.listar(texto, activo, pagina);
    }

    @GetMapping("/{id}")
    public ClienteResponse consultar(@PathVariable UUID id) {
        return clientes.consultar(id);
    }

    @PostMapping
    public ResponseEntity<ClienteResponse> crear(@Valid @RequestBody ClienteRequest pedido) {
        ClienteResponse creado = clientes.crear(pedido);
        return ResponseEntity.created(URI.create("/api/clientes/" + creado.id())).body(creado);
    }

    @PutMapping("/{id}")
    public ClienteResponse editar(@PathVariable UUID id, @Valid @RequestBody ClienteRequest pedido) {
        return clientes.editar(id, pedido);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> darDeBaja(@PathVariable UUID id) {
        clientes.darDeBaja(id);
        return ResponseEntity.noContent().build();
    }
}
