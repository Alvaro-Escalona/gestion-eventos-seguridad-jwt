package daw2a.gestioneventos.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import daw2a.gestioneventos.dominio.Rol;
import daw2a.gestioneventos.dominio.Usuario;
import daw2a.gestioneventos.repo.UsuarioRepo;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.yaml.snakeyaml.Yaml;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Prueba de conformidad del contrato OpenAPI frente a la API real.
 *
 * <p>Carga {@code gestioneventos-v1.yaml} con SnakeYAML y comprueba que:
 * <ul>
 *   <li>POST /auth/login devuelve 200 y el contrato declara la operacion publica (sin seguridad).</li>
 *   <li>GET /api/v1/eventos sin token devuelve 401 con cuerpo ApiError y el contrato declara esa respuesta 401 con bearerAuth.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
class ContratoOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepo usuarioRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void crearUsuariosDePrueba() {
        usuarioRepo.deleteAll();
        usuarioRepo.save(Usuario.builder()
                .username("organizador")
                .email("organizador@ejemplo.com")
                .password(passwordEncoder.encode("organizador123"))
                .rol(Rol.ORGANIZADOR)
                .build());
        usuarioRepo.save(Usuario.builder()
                .username("participante")
                .email("participante@ejemplo.com")
                .password(passwordEncoder.encode("participante123"))
                .rol(Rol.PARTICIPANTE)
                .build());
    }

    @Test
    void loginDevuelve200YContratoDeclaraOperacionPublica() throws Exception {
        Map<String, Object> contrato = cargarContrato();

        @SuppressWarnings("unchecked")
        Map<String, Object> paths = (Map<String, Object>) contrato.get("paths");
        Assertions.assertThat(paths).containsKey("/auth/login");

        @SuppressWarnings("unchecked")
        Map<String, Object> login = (Map<String, Object>) paths.get("/auth/login");
        @SuppressWarnings("unchecked")
        Map<String, Object> post = (Map<String, Object>) login.get("post");
        // Endpoint publico: security vacia.
        Assertions.assertThat((List<?>) post.get("security")).isEmpty();
        @SuppressWarnings("unchecked")
        Map<String, Object> responses = (Map<String, Object>) post.get("responses");
        Assertions.assertThat(responses).containsKey("200");

        // Flujo correcto: login con credenciales validas -> 200 con token.
        String cuerpo = "{\"username\":\"organizador\",\"password\":\"organizador123\"}";
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void eventosSinTokenDevuelve401YContratoDeclaraSeguridadGlobal() throws Exception {
        Map<String, Object> contrato = cargarContrato();

        // Seguridad global: bearerAuth en todas las operaciones salvo las que la anulan.
        List<?> globalSecurity = (List<?>) contrato.get("security");
        Assertions.assertThat(globalSecurity).hasSize(1);
        @SuppressWarnings("unchecked")
        Map<String, Object> globalRequisito = (Map<String, Object>) globalSecurity.get(0);
        Assertions.assertThat(globalRequisito).containsKey("bearerAuth");

        @SuppressWarnings("unchecked")
        Map<String, Object> paths = (Map<String, Object>) contrato.get("paths");
        Assertions.assertThat(paths).containsKey("/api/v1/eventos");

        @SuppressWarnings("unchecked")
        Map<String, Object> login = (Map<String, Object>) ((Map<String, Object>) paths.get("/auth/login")).get("post");
        // login es publico: anula la seguridad global con una lista vacia.
        Assertions.assertThat((List<?>) login.get("security")).isEmpty();
        @SuppressWarnings("unchecked")
        Map<String, Object> loginResponses = (Map<String, Object>) login.get("responses");
        Assertions.assertThat(loginResponses).containsKey("200");

        @SuppressWarnings("unchecked")
        Map<String, Object> eventos = (Map<String, Object>) paths.get("/api/v1/eventos");
        @SuppressWarnings("unchecked")
        Map<String, Object> get = (Map<String, Object>) eventos.get("get");
        @SuppressWarnings("unchecked")
        Map<String, Object> responses = (Map<String, Object>) get.get("responses");
        Assertions.assertThat(responses).containsKey("401");

        // Error del slice: peticion sin token -> 401 con cuerpo ApiError.
        MvcResult resultado = mockMvc.perform(get("/api/v1/eventos"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        JsonNode body = json.readTree(resultado.getResponse().getContentAsString());
        Assertions.assertThat(body.path("status").asInt()).isEqualTo(401);
        Assertions.assertThat(body.path("error").asText()).isEqualTo("Unauthorized");
        Assertions.assertThat(body.path("message").asText()).isNotEmpty();
        Assertions.assertThat(body.path("path").asText()).isEqualTo("/api/v1/eventos");
    }

    private Map<String, Object> cargarContrato() {
        Yaml yaml = new Yaml();
        return yaml.load(getClass().getResourceAsStream("/static/api-docs/gestioneventos-v1.yaml"));
    }
}
