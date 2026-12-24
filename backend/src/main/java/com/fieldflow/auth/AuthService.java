package com.fieldflow.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.auth.dto.LoginRequest;
import com.fieldflow.auth.dto.LoginResponse;
import com.fieldflow.auth.dto.UsuarioResponse;
import com.fieldflow.comun.error.NegocioException;

@Service
public class AuthService {

    /**
     * Hash BCrypt fijo (costo 10, el mismo de BCryptPasswordEncoder por defecto) que no corresponde a ninguna
     * cuenta. Se compara contra él cuando no hay usuario activo, para que los tres 401 tarden lo mismo.
     */
    private static final String HASH_FICTICIO = "$2a$10$tmU4tVmf5MHwCx8YuKcTWuLUOhJFtvPBsIJXJxf5CxjKInv5lfotS";

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;

    public AuthService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder, TokenService tokens) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
    }

    /** El mismo 401 para email inexistente, contraseña mala o usuario inactivo: no revela quién existe. */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest pedido) {
        Usuario usuario = usuarios.findByEmailIgnoreCase(Usuario.normalizarEmail(pedido.email()))
                .filter(Usuario::isActivo)
                .orElse(null);
        // Siempre una comparación BCrypt, haya o no usuario activo: misma latencia en los tres casos de 401.
        boolean coincide = passwordEncoder.matches(pedido.password(),
                usuario != null ? usuario.getPasswordHash() : HASH_FICTICIO);
        if (usuario == null || !coincide) {
            throw new NegocioException(HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS",
                    "Email o contraseña incorrectos.");
        }
        TokenService.TokenEmitido token = tokens.emitir(usuario);
        return new LoginResponse(token.token(), token.expiraEn(), UsuarioResponse.de(usuario));
    }
}
