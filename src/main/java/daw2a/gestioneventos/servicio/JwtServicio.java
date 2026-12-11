package daw2a.gestioneventos.servicio;

import daw2a.gestioneventos.dominio.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Emisión y validación de tokens JWT firmados con HMAC-SHA256 (jjwt 0.12.5).
 *
 * <p>El token incluye los claims exigidos por el enunciado:</p>
 * <ul>
 *   <li>{@code sub} → username</li>
 *   <li>{@code roles} → lista con el rol del usuario</li>
 *   <li>{@code jti} → identificador único del token (se usa para el logout)</li>
 *   <li>{@code iat} / {@code exp} → instante de emisión y caducidad</li>
 * </ul>
 *
 * <p>El logout invalida el token guardando su {@code jti} en una lista en
 * memoria hasta que el propio token caduque (límite mínimo del enunciado;
 * la blacklist persistente es ampliación).</p>
 */
@Service
public class JwtServicio {

    private static final String CLAIM_ROLES = "roles";

    private final SecretKey clave;
    private final Duration duracion;

    /**
     * jti revocado → instante en el que caduca el token. Pasada esa fecha la
     * entrada ya no aporta nada y se elimina.
     */
    private final Map<String, Instant> revocados = new ConcurrentHashMap<>();

    public JwtServicio(
            @Value("${app.jwt.secret}") String secreto,
            @Value("${app.jwt.expiration-minutes:60}") long minutos) {

        byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException(
                    "app.jwt.secret debe ocupar al menos 32 bytes para firmar con HS256");
        }
        this.clave = Keys.hmacShaKeyFor(bytes);
        this.duracion = Duration.ofMinutes(minutos);
    }

    /** Genera un token firmado para el usuario dado. */
    public String generarToken(Usuario usuario) {
        Instant ahora = Instant.now();
        return Jwts.builder()
                .subject(usuario.getUsername())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plus(duracion)))
                .claim(CLAIM_ROLES, List.of(usuario.getRol().name()))
                .signWith(clave, Jwts.SIG.HS256)
                .compact();
    }

    /** Segundos de validez que tendrán los tokens emitidos a partir de ahora. */
    public long segundosDeValidez() {
        return duracion.toSeconds();
    }

    /**
     * Parsea y valida firma, fechas y estructura del token.
     *
     * @throws JwtException si el token no es válido
     */
    public Claims validar(String token) {
        // jjwt ya verifica firma, iat, nbf y exp con la tolerancia por defecto.
        // No se usa requireIssuedAt: ese método exige igualdad EXACTA del iat
        // (no "anterior a"), y rechazaría todos los tokens.
        return Jwts.parser()
                .verifyWith(clave)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Marca el {@code jti} como inválido hasta la caducidad del token. */
    public void revocar(String jti, Instant caduca) {
        if (jti == null || caduca == null) {
            return;
        }
        if (caduca.isBefore(Instant.now())) {
            return;
        }
        revocados.put(jti, caduca);
        limpiarCaducados();
    }

    /** @return {@code true} si el token fue invalidado por logout. */
    public boolean estaRevocado(String jti) {
        if (jti == null) {
            return false;
        }
        Instant caduca = revocados.get(jti);
        if (caduca == null) {
            return false;
        }
        if (caduca.isBefore(Instant.now())) {
            revocados.remove(jti);
            return false;
        }
        return true;
    }

    /** Número de tokens en la blacklist (útil para tests y para el informe). */
    public int totalRevocados() {
        limpiarCaducados();
        return revocados.size();
    }

    private void limpiarCaducados() {
        Instant ahora = Instant.now();
        revocados.entrySet().removeIf(e -> e.getValue().isBefore(ahora));
    }
}
