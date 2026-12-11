package daw2a.gestioneventos.dto;

import daw2a.gestioneventos.dominio.Rol;
import daw2a.gestioneventos.dominio.Usuario;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** DTO de salida para {@code GET /auth/me}. Nunca expone la contraseña. */
@Getter
@AllArgsConstructor
public class UsuarioResponseDTO {

    private final Long id;
    private final String username;
    private final String email;
    private final Rol rol;

    public static UsuarioResponseDTO desde(Usuario usuario) {
        return new UsuarioResponseDTO(
                usuario.getId(),
                usuario.getUsername(),
                usuario.getEmail(),
                usuario.getRol());
    }
}
