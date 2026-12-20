package com.fieldflow.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.auth.dto.EmailValido;
import com.fieldflow.auth.dto.LoginRequest;
import com.fieldflow.auth.dto.MaximoBytesUtf8;
import com.fieldflow.comun.config.FieldflowProperties;

/**
 * Crea el primer ADMIN al arrancar si la tabla de usuarios está vacía y las variables
 * ADMIN_INICIAL_EMAIL y ADMIN_INICIAL_PASSWORD están definidas. Si ya hay usuarios, no hace nada.
 * Si están definidas pero el login las rechazaría (mismas reglas que LoginRequest), la app no arranca.
 */
@Component
public class AdminInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInicial.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final FieldflowProperties props;

    public AdminInicial(UsuarioRepository usuarios, PasswordEncoder passwordEncoder, FieldflowProperties props) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        FieldflowProperties.AdminInicial config = props.adminInicial();
        if (config == null || !config.definido()) {
            return;
        }
        validar(config);
        if (usuarios.count() > 0) {
            return;
        }
        usuarios.save(new Usuario(config.nombre(), config.email(), passwordEncoder.encode(config.password()), Rol.ADMIN));
        log.info("Se creó el administrador inicial {}", Usuario.normalizarEmail(config.email()));
    }

    private static void validar(FieldflowProperties.AdminInicial config) {
        if (!EmailValido.Validador.esValido(config.email().trim())) {
            throw new IllegalStateException(
                    "ADMIN_INICIAL_EMAIL no es un email válido (formato o más de " + EmailValido.MAXIMO + " caracteres).");
        }
        if (!MaximoBytesUtf8.Validador.cabe(config.password(), LoginRequest.MAXIMO_BYTES_PASSWORD)) {
            throw new IllegalStateException(
                    "ADMIN_INICIAL_PASSWORD tiene más de " + LoginRequest.MAXIMO_BYTES_PASSWORD + " bytes UTF-8.");
        }
    }
}
