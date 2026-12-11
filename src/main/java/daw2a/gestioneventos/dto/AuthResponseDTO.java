package daw2a.gestioneventos.dto;

import daw2a.gestioneventos.dominio.Rol;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * DTO de salida de {@code POST /auth/login} y {@code POST /auth/register}.
 * No contiene la contraseña.
 */
@Getter
@AllArgsConstructor
public class AuthResponseDTO {

    /** Token JWT firmado. Se envía como {@code Authorization: Bearer <token>}. */
    private final String token;

    /** Tipo de esquema de autorización, siempre {@code Bearer}. */
    private final String type;

    /** Segundos que queda válido el token. */
    private final long expiresIn;

    private final String username;

    private final Rol rol;

    public static AuthResponseDTO bearer(String token, long expiresIn, String username, Rol rol) {
        return new AuthResponseDTO(token, "Bearer", expiresIn, username, rol);
    }
}
