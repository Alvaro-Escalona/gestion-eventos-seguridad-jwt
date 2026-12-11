package daw2a.gestioneventos.config;

import daw2a.gestioneventos.servicio.JwtServicio;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Configuración de seguridad de la API.
 *
 * <h2>Qué protege</h2>
 * <ul>
 *   <li>Públicos: {@code POST /auth/login}, {@code POST /auth/register},
 *       documentación, consola H2 (solo existe en dev) y preflight CORS.</li>
 *   <li>Cualquier {@code POST}/{@code PUT}/{@code DELETE} bajo
 *       {@code /api/v1} → solo rol {@code ORGANIZADOR}.</li>
 *   <li>El resto (GETs y {@code /auth/me}, {@code /auth/logout}) → cualquier
 *       usuario autenticado.</li>
 * </ul>
 *
 * <h2>Por qué es stateless</h2>
 * La API se consume desde Angular con un token por petición, así que no hay
 * sesión de servidor: cada request valida su propio JWT en {@link JwtFiltro}.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String PREFIJO_API = "/api/v1/";

    /** Rutas que no requieren token. */
    private static final String[] RUTAS_PUBLICAS = {
            "/auth/login",
            "/auth/register",
            "/api-docs/**",
            "/h2-console/**",
            "/error"
    };

    @Value("${app.cors.allowed-origins:http://localhost:4200}")
    private List<String> orígenesPermitidos;

    /**
     * La cadena se monta con el {@link JwtFiltro} recibido como parámetro del
     * {@code @Bean}: así evitamos la dependencia circular de inyectarlo en el
     * constructor de esta misma configuración.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtFiltro jwtFiltro) throws Exception {
        http
                // API stateless con token: no hay sesión ni cookies que proteger.
                .csrf(CsrfConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // La consola H2 (solo en dev) se sirve dentro de un iframe.
                .headers(h -> h.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin))
                .authorizeHttpRequests(auth -> auth
                        // El error de seguridad lo pinta el entry point, no una ruta.
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                        // Preflight CORS de Angular.
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(RUTAS_PUBLICAS).permitAll()
                        // Escrituras de la API: solo ORGANIZADOR.
                        .requestMatchers(HttpMethod.POST, PREFIJO_API + "**").hasRole("ORGANIZADOR")
                        .requestMatchers(HttpMethod.PUT, PREFIJO_API + "**").hasRole("ORGANIZADOR")
                        .requestMatchers(HttpMethod.DELETE, PREFIJO_API + "**").hasRole("ORGANIZADOR")
                        // Consultas y endpoints de sesión: autenticación obligatoria.
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(entryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .addFilterBefore(jwtFiltro, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /** Orígenes, métodos y cabeceras permitidos para el cliente Angular. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(orígenesPermitidos);
        config.setAllowedMethods(List.of(
                HttpMethod.GET.name(), HttpMethod.POST.name(), HttpMethod.PUT.name(),
                HttpMethod.DELETE.name(), HttpMethod.OPTIONS.name(), HttpMethod.PATCH.name()));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setExposedHeaders(List.of("Authorization"));
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Filtro que valida el JWT de cada petición. */
    @Bean
    public JwtFiltro jwtFiltro(JwtServicio jwtServicio,
                               org.springframework.security.core.userdetails.UserDetailsService usuarioDetailsService) {
        return new JwtFiltro(jwtServicio, usuarioDetailsService);
    }
    /**
     * El filtro JWT ya viaja dentro de la {@code SecurityFilterChain}; sin
     * este {@code FilterRegistrationBean} Spring Boot lo inscribiría además
     * como filtro servlet y se ejecutaría dos veces.
     */
    @Bean
    public FilterRegistrationBean<JwtFiltro> jwtFiltroFueraDelRegistro(JwtFiltro filtro) {
        FilterRegistrationBean<JwtFiltro> registro = new FilterRegistrationBean<>(filtro);
        registro.setEnabled(false);
        return registro;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }

    /** 401: no hay token o el token no es válido. */
    private AuthenticationEntryPoint entryPoint() {
        return (request, response, authException) ->
                escribirError(response, request, HttpServletResponse.SC_UNAUTHORIZED,
                        "Unauthorized",
                        "Se requiere un token JWT válido para acceder a este recurso");
    }

    /** 403: el token es válido pero el rol no permite la operación. */
    private AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) ->
                escribirError(response, request, HttpServletResponse.SC_FORBIDDEN,
                        "Forbidden",
                        "Tu rol no tiene permiso para realizar esta operación");
    }

    /**
     * Escribe la respuesta de error con la misma forma que
     * {@code ApiExceptionHandler}, para que el cliente vea un único formato.
     *
     * <p>El JSON se construye a mano: los mensajes son constantes de este
     * clase, así que no hay riesgo de inyección y evitamos depender de un
     * serializador en plena cadena de filtros de seguridad.</p>
     */
    private void escribirError(HttpServletResponse response,
                               HttpServletRequest request,
                               int status,
                               String error,
                               String mensaje) throws java.io.IOException {

        String json = "{"
                + "\"timestamp\":\"" + LocalDateTime.now() + "\","
                + "\"status\":" + status + ","
                + "\"error\":\"" + escapar(error) + "\","
                + "\"message\":\"" + escapar(mensaje) + "\","
                + "\"path\":\"" + escapar(request.getRequestURI()) + "\""
                + "}";

        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json);
    }

    /** Escapa comillas y barras inversas para un valor dentro de una cadena JSON. */
    private static String escapar(String valor) {
        if (valor == null) {
            return "";
        }
        return valor.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
