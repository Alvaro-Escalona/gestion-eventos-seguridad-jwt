package daw2a.gestioneventos.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import daw2a.gestioneventos.dominio.Organizador;
import daw2a.gestioneventos.dominio.Rol;
import daw2a.gestioneventos.dominio.Usuario;
import daw2a.gestioneventos.repo.OrganizadorRepo;
import daw2a.gestioneventos.repo.UsuarioRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Pruebas de autorización por roles y de CORS sobre el contexto completo.
 *
 * <ul>
 *   <li>Sin token → 401.</li>
 *   <li>{@code PARTICIPANTE} → puede leer, pero no escribir (403).</li>
 *   <li>{@code ORGANIZADOR} → puede escribir.</li>
 *   <li>CORS solo permite el origen del cliente Angular.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
class SeguridadEndPointsTest {

    private static final String ORIGEN_OK = "http://localhost:4200";
    private static final String ORIGEN_KO = "http://ejemplo-malo.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepo usuarioRepo;

    @Autowired
    private OrganizadorRepo organizadorRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    private Long organizadorId;

    @BeforeEach
    void preparar() {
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

        organizadorId = organizadorRepo
                .save(Organizador.builder().nombre("Org-" + UUID.randomUUID()).build())
                .getId();
    }

    // ---------------------------------------------------------- lecturas ---

    @Test
    void leerEventosSinTokenDevuelve401() throws Exception {
        mockMvc.perform(get("/api/v1/eventos"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void leerEventosConTokenParticipanteDevuelve200() throws Exception {
        String token = login("participante", "participante123");

        mockMvc.perform(get("/api/v1/eventos")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void tokenFalsificadoDevuelve401() throws Exception {
        mockMvc.perform(get("/api/v1/eventos")
                        .header("Authorization", "Bearer esto-no-es-un-token"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------- escritura ---

    @Test
    void crearEventoSinTokenDevuelve401() throws Exception {
        mockMvc.perform(post("/api/v1/eventos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoEvento()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crearEventoComoParticipanteDevuelve403() throws Exception {
        String token = login("participante", "participante123");

        mockMvc.perform(post("/api/v1/eventos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoEvento()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void borrarEventoComoParticipanteDevuelve403() throws Exception {
        String token = login("participante", "participante123");

        mockMvc.perform(delete("/api/v1/eventos/1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void crearEventoComoOrganizadorDevuelve201() throws Exception {
        String token = login("organizador", "organizador123");

        mockMvc.perform(post("/api/v1/eventos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoEvento()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.organizadorId").value(organizadorId));
    }

    // --------------------------------------------------------------- CORS ---

    @Test
    void preflightDelOrigenDeAngularPermitido() throws Exception {
        mockMvc.perform(options("/api/v1/eventos")
                        .header("Origin", ORIGEN_OK)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ORIGEN_OK));
    }

    @Test
    void preflightDeOrigenDistintoRechazado() throws Exception {
        mockMvc.perform(options("/api/v1/eventos")
                        .header("Origin", ORIGEN_KO)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    // ------------------------------------------------------------ helpers ---

    private String cuerpoEvento() {
        return "{"
                + "\"nombre\":\"Ev-" + UUID.randomUUID() + "\","
                + "\"descripcion\":\"Evento de prueba\","
                + "\"fechaInicio\":\"2030-01-01T10:00:00\","
                + "\"fechaFin\":\"2030-01-01T18:00:00\","
                + "\"organizadorId\":" + organizadorId
                + "}";
    }

    private String login(String username, String password) throws Exception {
        String cuerpo = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        MvcResult resultado = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode token = json.readTree(resultado.getResponse().getContentAsString()).get("token");
        return token.asText();
    }
}
