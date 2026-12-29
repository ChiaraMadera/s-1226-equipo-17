package com.fieldflow.ordenes;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fieldflow.ordenes.dto.CrearOrdenRequest;
import com.fieldflow.ordenes.dto.OrdenResponse;

import jakarta.validation.Valid;

/** CU-06. Solo ADMIN: SeguridadConfig restringe /api/** a ese rol. */
@RestController
@RequestMapping("/api/ordenes")
public class OrdenController {

    private final OrdenService ordenes;

    public OrdenController(OrdenService ordenes) {
        this.ordenes = ordenes;
    }

    /** Crea la OT; quien la crea es el usuario del token (claim "sub"). */
    @PostMapping
    public ResponseEntity<OrdenResponse> crear(@Valid @RequestBody CrearOrdenRequest pedido,
            @AuthenticationPrincipal Jwt token) {
        OrdenResponse creada = ordenes.crear(pedido, UUID.fromString(token.getSubject()));
        return ResponseEntity.created(URI.create("/api/ordenes/" + creada.id())).body(creada);
    }
}
