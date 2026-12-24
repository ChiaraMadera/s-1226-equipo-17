package com.fieldflow.auth;

import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.fieldflow.comun.config.FieldflowProperties;

/** Emite el JWT del login. El claim "rol" es el que usa la seguridad para autorizar. */
@Service
public class TokenService {

    public record TokenEmitido(String token, Instant expiraEn) {
    }

    private final JwtEncoder encoder;
    private final FieldflowProperties props;

    public TokenService(JwtEncoder encoder, FieldflowProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    public TokenEmitido emitir(Usuario usuario) {
        Instant ahora = Instant.now();
        Instant expira = ahora.plus(props.jwt().duracion());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(usuario.getId().toString())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim("rol", usuario.getRol().name())
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new TokenEmitido(token, expira);
    }
}
