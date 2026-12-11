package daw2a.gestioneventos.servicio;

import daw2a.gestioneventos.dominio.Rol;
import daw2a.gestioneventos.dominio.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias de {@link JwtServicio}: claims exigidos por el enunciado,
 * firma, caducidad y la blacklist de logout.
 *
 * <p>No hace falta contexto Spring: el servicio se construye directamente con
 * un secreto de prueba de más de 32 bytes.</p>
 */
class JwtServicioTest {

    private static final String SECRETO =
            "clave-de-pruebas-gestioneventos-2026-solo-para-tests";

    private JwtServicio servicio;

    @BeforeEach
    void preparar() {
        servicio = new JwtServicio(SECRETO, 60);
    }

    private Usuario usuario(Rol rol) {
        return Usuario.builder()
                .username("ana")
                .email("ana@ejemplo.com")
                .password("$2a$10$abcdefghijklmnopqrstuv")
                .rol(rol)
                .build();
    }

    // ------------------------------------------------------------ claims ---

    @Test
    void elTokenLlevaLosClaimsExigidosPorElEnunciado() {
        String token = servicio.generarToken(usuario(Rol.ORGANIZADOR));

        Claims claims = servicio.validar(token);

        // sub = identificador del usuario.
        assertEquals("ana", claims.getSubject());
        // iat / exp presentes y en orden.
        assertNotNull(claims.getIssuedAt());
        assertNotNull(claims.getExpiration());
        assertTrue(claims.getExpiration().after(claims.getIssuedAt()));
        // jti único para poder revocarlo en el logout.
        assertNotNull(claims.getId());
        assertFalse(claims.getId().isBlank());
        // rol dentro de "roles".
        @SuppressWarnings("unchecked")
        List<String> roles = claims.get("roles", List.class);
        assertEquals(List.of("ORGANIZADOR"), roles);
    }

    @Test
    void cadaTokenTieneUnJtiDistinto() {
        Claims primero = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));
        Claims segundo = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));

        assertNotEquals(primero.getId(), segundo.getId());
    }

    // ------------------------------------------------------------- firma ---

    @Test
    void unTokenFirmadoConOtraClaveEsRechazado() {
        JwtServicio otro = new JwtServicio(
                "otro-secreto-completamente-distinto-2026-aaaa", 60);
        String tokenAjeno = otro.generarToken(usuario(Rol.PARTICIPANTE));

        assertThrows(JwtException.class, () -> servicio.validar(tokenAjeno));
    }

    @Test
    void unTokenManipuladoEsRechazado() {
        String token = servicio.generarToken(usuario(Rol.PARTICIPANTE));
        // Cambiar un carácter de la firma debe romper la validación.
        String manipulado = token.substring(0, token.length() - 2)
                + (token.endsWith("A") ? "B" : "A");

        assertThrows(JwtException.class, () -> servicio.validar(manipulado));
    }

    @Test
    void unTextoQueNoEsUnTokenEsRechazado() {
        assertThrows(JwtException.class, () -> servicio.validar("esto-no-es-un-jwt"));
    }

    // ----------------------------------------------------------- caducidad ---

    @Test
    void unTokenCaducadoEsRechazado() {
        JwtServicio corto = new JwtServicio(SECRETO, -1);
        String caducado = corto.generarToken(usuario(Rol.PARTICIPANTE));

        assertThrows(ExpiredJwtException.class, () -> servicio.validar(caducado));
    }

    @Test
    void laValidezConfiguradaSeReflejaEnElToken() {
        JwtServicio diezMinutos = new JwtServicio(SECRETO, 10);

        assertEquals(600, diezMinutos.segundosDeValidez());
        assertEquals(3600, servicio.segundosDeValidez());

        Claims claims = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));
        long segundos = (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000;
        assertEquals(3600, segundos);
    }

    // ----------------------------------------------------------- blacklist ---

    @Test
    void revocarMarcaElJtiComoInvalido() {
        Claims claims = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));

        assertFalse(servicio.estaRevocado(claims.getId()));

        servicio.revocar(claims.getId(), claims.getExpiration().toInstant());

        assertTrue(servicio.estaRevocado(claims.getId()));
        assertEquals(1, servicio.totalRevocados());
    }

    @Test
    void revocarNoAfectaAOtrosTokens() {
        Claims uno = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));
        Claims dos = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));

        servicio.revocar(uno.getId(), uno.getExpiration().toInstant());

        assertTrue(servicio.estaRevocado(uno.getId()));
        assertFalse(servicio.estaRevocado(dos.getId()));
    }

    @Test
    void unJtiYaCaducadoNoSeRevoca() {
        servicio.revocar("jti-viejo", Instant.now().minusSeconds(10));

        assertFalse(servicio.estaRevocado("jti-viejo"));
        assertEquals(0, servicio.totalRevocados());
    }

    @Test
    void revocarConDatosNulosNoFalla() {
        assertDoesNotThrow(() -> servicio.revocar(null, null));
        assertDoesNotThrow(() -> servicio.revocar("jti", null));
        assertEquals(0, servicio.totalRevocados());
    }

    @Test
    void laBlacklistSeLimpiaCuandoElTokenCaduca() {
        Claims claims = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));
        Instant yaCaducado = Instant.now().minusSeconds(5);

        servicio.revocar(claims.getId(), yaCaducado);

        // Al estar caducado ni siquiera se guarda.
        assertEquals(0, servicio.totalRevocados());
        assertFalse(servicio.estaRevocado(claims.getId()));
    }

    // ------------------------------------------------------- secreto corto ---

    @Test
    void unSecretoCortoFallaAlArrancar() {
        assertThrows(IllegalStateException.class,
                () -> new JwtServicio("corto", 60));
    }

    // ------------------------------------------------------- fechas utiles ---

    @Test
    void elTokenNoPuedeEmitirseEnElFuturo() {
        Claims claims = servicio.validar(servicio.generarToken(usuario(Rol.PARTICIPANTE)));

        Date emitido = claims.getIssuedAt();
        assertFalse(emitido.after(new Date(System.currentTimeMillis() + 60_000)),
                "iat no puede estar más de un minuto en el futuro");
    }
}
