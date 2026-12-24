package com.fieldflow.comun.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración propia de FieldFlow (prefijo "fieldflow" en application.yml).
 *
 * @param cors          dominios que pueden llamar a la API desde el navegador
 * @param origenSecreto encabezado que agrega Cloudflare; si "valor" está vacío, el filtro no se aplica
 * @param jwt           secreto para firmar los tokens (HS256, al menos 32 bytes) y su duración
 * @param adminInicial  primer ADMIN que se crea al arrancar si no hay usuarios
 */
@ConfigurationProperties(prefix = "fieldflow")
public record FieldflowProperties(Cors cors, OrigenSecreto origenSecreto, Jwt jwt, AdminInicial adminInicial) {

    public record Cors(List<String> origenesPermitidos) {
    }

    public record OrigenSecreto(String encabezado, String valor) {

        public boolean activo() {
            return valor != null && !valor.isBlank();
        }
    }

    public record Jwt(String secreto, Duration duracion) {
    }

    public record AdminInicial(String email, String nombre, String password) {

        public boolean definido() {
            return email != null && !email.isBlank() && password != null && !password.isBlank();
        }
    }
}
