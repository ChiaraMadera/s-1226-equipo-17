package com.fieldflow.comun.seguridad;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.fieldflow.comun.config.FieldflowProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * API sin estado: sin sesiones ni CSRF, autenticación por JWT firmado con HS256 (CU-01).
 * Público: login, health check y Swagger. /api/mis-ordenes/** es del TECNICO; el resto de /api es del ADMIN.
 */
@Configuration
@EnableConfigurationProperties(FieldflowProperties.class)
public class SeguridadConfig {

    private static final AuthenticationEntryPoint NO_AUTENTICADO = (req, res, ex) -> RespuestaError.escribir(res, 401,
            "NO_AUTENTICADO", "Tu sesión no es válida o venció.");

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, FieldflowProperties props) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new OrigenSecretoFilter(props.origenSecreto()), SecurityContextHolderFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/**", "/actuator/health/**",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/api/mis-ordenes", "/api/mis-ordenes/**").hasRole("TECNICO")
                        .requestMatchers("/api/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(resolverSinLogin())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(convertidorDeRol()))
                        .authenticationEntryPoint(NO_AUTENTICADO))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(NO_AUTENTICADO)
                        .accessDeniedHandler((req, res, ex) -> RespuestaError.escribir(res, 403,
                                "SIN_PERMISO", "No tienes permiso para esta acción.")));
        return http.build();
    }

    /** El claim "rol" del token se convierte en la autoridad ROLE_ADMIN o ROLE_TECNICO. */
    private static JwtAuthenticationConverter convertidorDeRol() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("rol");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(roles);
        return convertidor;
    }

    /**
     * /api/auth/** es público: un token viejo o inválido que el navegador todavía manda no se lee, así el login
     * responde normalmente (200 o CREDENCIALES_INVALIDAS) en vez de NO_AUTENTICADO.
     */
    private static BearerTokenResolver resolverSinLogin() {
        DefaultBearerTokenResolver porDefecto = new DefaultBearerTokenResolver();
        RequestMatcher auth = PathPatternRequestMatcher.withDefaults().matcher("/api/auth/**");
        return pedido -> auth.matches(pedido) ? null : porDefecto.resolve(pedido);
    }

    /** Sin secreto válido o sin duración positiva del token, la app no arranca. */
    @Bean
    SecretKey claveJwt(FieldflowProperties props) {
        String secreto = props.jwt() == null ? null : props.jwt().secreto();
        if (secreto == null || secreto.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Falta JWT_SECRETO o tiene menos de 32 bytes.");
        }
        Duration duracion = props.jwt().duracion();
        if (duracion == null || duracion.isZero() || duracion.isNegative()) {
            throw new IllegalStateException("JWT_DURACION debe ser mayor que cero.");
        }
        return new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey claveJwt) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(claveJwt));
    }

    /** Además de las validaciones por defecto (vencimiento), exige el claim "exp": un token sin él no vale. */
    @Bean
    JwtDecoder jwtDecoder(SecretKey claveJwt) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(claveJwt).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<Jwt>(JwtValidators.createDefault(),
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull)));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(FieldflowProperties props) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(props.cors().origenesPermitidos());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Location"));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
