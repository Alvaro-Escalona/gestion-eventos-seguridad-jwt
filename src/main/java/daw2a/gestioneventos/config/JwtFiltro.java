package daw2a.gestioneventos.config;

import daw2a.gestioneventos.servicio.JwtServicio;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Filtro JWT: en cada petición lee {@code Authorization: Bearer <token>},
 * valida firma, caducidad y que el {@code jti} no haya sido revocado, y si es
 * correcto construye la {@code Authentication} a partir del
 * {@link UserDetailsService}.
 *
 * <p>Si el token falta o no es válido no se autentica y se deja pasar la
 * petición: los endpoints protegidos responderán entonces 401 desde el
 * entry point de seguridad.</p>
 *
 * <p>No lleva {@code @Component}: se declara como {@code @Bean} en
 * {@link SecurityConfig} para que los slices {@code @WebMvcTest} no carguen un
 * filtro que necesita un contexto completo.</p>
 */
public class JwtFiltro extends OncePerRequestFilter {

    private static final String PREFIJO_BEARER = "Bearer ";

    private final JwtServicio jwtServicio;
    private final UserDetailsService userDetailsService;

    public JwtFiltro(JwtServicio jwtServicio, UserDetailsService userDetailsService) {
        this.jwtServicio = jwtServicio;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String cabecera = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (cabecera == null || !cabecera.startsWith(PREFIJO_BEARER)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = cabecera.substring(PREFIJO_BEARER.length()).trim();
        if (!token.isEmpty() && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtServicio.validar(token);

                if (!jwtServicio.estaRevocado(claims.getId())) {
                    UserDetails usuario = userDetailsService.loadUserByUsername(claims.getSubject());
                    UsernamePasswordAuthenticationToken autenticacion =
                            new UsernamePasswordAuthenticationToken(
                                    usuario, null, usuario.getAuthorities());
                    autenticacion.setDetails(
                            new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(autenticacion);
                }
            } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
                // Token inválido o usuario inexistente: se continúa sin autenticación.
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }
}
