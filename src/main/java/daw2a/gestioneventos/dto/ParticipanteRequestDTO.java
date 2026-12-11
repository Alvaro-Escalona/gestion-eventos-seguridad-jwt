package daw2a.gestioneventos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO de entrada para {@code POST /api/v1/participantes}.
 *
 * <p>La asignación a un evento no se hace aquí: es una operación pendiente en
 * el starter ({@code EventoServicio.agregarParticipante} todavía no está
 * implementada) y queda fuera del alcance de la capa de seguridad.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ParticipanteRequestDTO {

    @NotBlank(message = "El nombre es obligatorio")
    private String nombre;

    @NotBlank(message = "El usuario es obligatorio")
    @Size(min = 6, max = 15, message = "El usuario debe tener entre 6 y 15 caracteres")
    private String usuario;

    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 6, max = 72, message = "La contraseña debe tener entre 6 y 72 caracteres")
    private String contrasenia;
}
