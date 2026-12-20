package com.fieldflow.auth;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fieldflow.auth.dto.LoginRequest;
import com.fieldflow.auth.dto.LoginResponse;

import jakarta.validation.Valid;

/** CU-01. Cerrar sesión no tiene endpoint: la app descarta el token. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest pedido) {
        return authService.login(pedido);
    }
}
