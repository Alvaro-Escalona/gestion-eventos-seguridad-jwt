package daw2a.gestioneventos.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import daw2a.gestioneventos.dominio.Rol;
import daw2a.gestioneventos.dominio.Usuario;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Pruebas de los cuatro endpoints de autenticación sobre el contexto completo
 * (con la cadena de seguridad real montada).
 *
 * <p>Se ejecuta con el perfil {@code test}, donde {@code DataInitializer} no
 * carga datos, así que los usuarios se crean aquí en cada prueba.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControladorTest {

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

    // ---------------------------------------------------------- register ---

    @Test
    void registerDevuelveTokenYRolParticipante() throws Exception {
        String cuerpo = "{\"username\":\"nuevo\",\"email\":\"nuevo@ejemplo.com\","
                + "\"password\":\"clave12345\"}";

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.type").value("Bearer"))
                .andExpect(jsonPath("$.username").value("nuevo"))
                // El registro abierto nunca puede otorgar ORGANIZADOR.
                .andExpect(jsonPath("$.rol").value("PARTICIPANTE"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void registerRechazaUsernameDuplicado() throws Exception {
        String cuerpo = "{\"username\":\"organizador\",\"email\":\"otro@ejemplo.com\","
                + "\"password\":\"clave12345\"}";

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void registerValidaLosCampos() throws Exception {
        // Contraseña demasiado corta y email sin formato.
        String cuerpo = "{\"username\":\"x\",\"email\":\"no-es-email\",\"password\":\"123\"}";

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // ------------------------------------------------------------- login ---

    @Test
    void loginDevuelveTokenFirmado() throws Exception {
        String cuerpo = "{\"username\":\"organizador\",\"password\":\"organizador123\"}";

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.type").value("Bearer"))
                .andExpect(jsonPath("$.rol").value("ORGANIZADOR"));
    }

    @Test
    void loginConPasswordIncorrectoDevuelve401() throws Exception {
        String cuerpo = "{\"username\":\"organizador\",\"password\":\"otra-clave\"}";

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    // --------------------------------------------------------------- me ----

    @Test
    void meSinTokenDevuelve401() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/auth/me"));
    }

    @Test
    void meDevuelveElUsuarioSinPassword() throws Exception {
        String token = login("participante", "participante123");

        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("participante"))
                .andExpect(jsonPath("$.email").value("participante@ejemplo.com"))
                .andExpect(jsonPath("$.rol").value("PARTICIPANTE"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    // ------------------------------------------------------------ logout ---

    @Test
    void logoutInvalidaElTokenEnServidor() throws Exception {
        String token = login("participante", "participante123");

        // Antes del logout el token funciona.
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isNotEmpty());

        // Después del logout el mismo token deja de servir.
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    // ----------------------------------------------------------- helpers ---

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
