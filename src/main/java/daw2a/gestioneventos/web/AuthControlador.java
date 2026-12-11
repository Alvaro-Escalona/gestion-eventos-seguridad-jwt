package daw2a.gestioneventos.web;

import daw2a.gestioneventos.dominio.Rol;
import daw2a.gestioneventos.dominio.Usuario;
import daw2a.gestioneventos.dto.AuthResponseDTO;
import daw2a.gestioneventos.dto.LoginRequestDTO;
import daw2a.gestioneventos.dto.RegisterRequestDTO;
import daw2a.gestioneventos.dto.UsuarioResponseDTO;
import daw2a.gestioneventos.exception.UsuarioDuplicadoException;
import daw2a.gestioneventos.repo.UsuarioRepo;
import daw2a.gestioneventos.servicio.JwtServicio;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Endpoints de autenticación.
 *
 * <table>
 *   <tr><th>Método</th><th>Ruta</th><th>Acceso</th></tr>
 *   <tr><td>POST</td><td>{@code /auth/register}</td><td>público</td></tr>
 *   <tr><td>POST</td><td>{@code /auth/login}</td><td>público</td></tr>
 *   <tr><td>GET</td><td>{@code /auth/me}</td><td>autenticado</td></tr>
 *   <tr><td>POST</td><td>{@code /auth/logout}</td><td>autenticado</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/auth")
public class AuthControlador {

    private static final String PREFIJO_BEARER = "Bearer ";

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepo usuarioRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtServicio jwtServicio;

    public AuthControlador(AuthenticationManager authenticationManager,
                           UsuarioRepo usuarioRepo,
                           PasswordEncoder passwordEncoder,
                           JwtServicio jwtServicio) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepo = usuarioRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtServicio = jwtServicio;
    }

    /** Alta de usuario. El rol que se otorga en el registro abierto es {@code PARTICIPANTE}. */
    @PostMapping("/register")
    public ResponseEntity<AuthResponseDTO> registrar(@Valid @RequestBody RegisterRequestDTO datos) {
        String username = datos.getUsername().trim();
        String email = datos.getEmail().trim().toLowerCase();

        if (usuarioRepo.existsByUsername(username)) {
            throw new UsuarioDuplicadoException("Ya existe un usuario con el username '" + username + "'");
        }
        if (usuarioRepo.existsByEmail(email)) {
            throw new UsuarioDuplicadoException("Ya existe un usuario con el email '" + email + "'");
        }

        Usuario nuevo = Usuario.builder()
                .username(username)
                .email(email)
                // El registro abierto nunca otorga ORGANIZADOR: permitirlo sería
                // una escalada de privilegios. Ese rol se asigna desde datos.
                .password(passwordEncoder.encode(datos.getPassword()))
                .rol(Rol.PARTICIPANTE)
                .build();

        usuarioRepo.save(nuevo);
        return ResponseEntity.status(HttpStatus.CREATED).body(emitirToken(nuevo));
    }

    /** Devuelve un JWT firmado si las credenciales son correctas. */
    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody LoginRequestDTO datos) {
        Authentication autenticacion = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(datos.getUsername(), datos.getPassword()));

        SecurityContextHolder.getContext().setAuthentication(autenticacion);

        Usuario usuario = usuarioRepo.findByUsername(datos.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException(
                        "Autenticado pero el usuario ya no existe: " + datos.getUsername()));

        return ResponseEntity.ok(emitirToken(usuario));
    }

    /** Devuelve el usuario autenticado. Nunca incluye la contraseña. */
    @GetMapping("/me")
    public ResponseEntity<UsuarioResponseDTO> me() {
        return ResponseEntity.ok(UsuarioResponseDTO.desde(usuarioActual()));
    }

    /**
     * Invalida el token en servidor añadiendo su {@code jti} a la lista de
     * tokens revocados hasta que el propio token caduque.
     */
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String autorizacion) {

        if (autorizacion != null && autorizacion.startsWith(PREFIJO_BEARER)) {
            String token = autorizacion.substring(PREFIJO_BEARER.length()).trim();
            try {
                Claims claims = jwtServicio.validar(token);
                jwtServicio.revocar(claims.getId(), claims.getExpiration().toInstant());
            } catch (JwtException | IllegalArgumentException ex) {
                // Si el token ya no es válido no hay nada que revocar.
            }
        }

        return ResponseEntity.ok(Map.of(
                "message", "Sesión cerrada: el token deja de ser válido",
                "tokensRevocados", String.valueOf(jwtServicio.totalRevocados())));
    }

    private AuthResponseDTO emitirToken(Usuario usuario) {
        String token = jwtServicio.generarToken(usuario);
        return AuthResponseDTO.bearer(
                token, jwtServicio.segundosDeValidez(), usuario.getUsername(), usuario.getRol());
    }

    private Usuario usuarioActual() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();

        final String username;
        if (autenticacion == null) {
            throw new UsernameNotFoundException("No hay ninguna autenticación activa");
        }
        Object principal = autenticacion.getPrincipal();
        username = (principal instanceof UserDetails detalles)
                ? detalles.getUsername()
                : autenticacion.getName();

        if (username == null || username.isBlank()) {
            throw new UsernameNotFoundException("No hay ninguna autenticación activa");
        }

        final String nombre = username;
        return usuarioRepo.findByUsername(nombre)
                .orElseThrow(() -> new UsernameNotFoundException(
                        "El usuario autenticado ya no existe: " + nombre));
    }
}
