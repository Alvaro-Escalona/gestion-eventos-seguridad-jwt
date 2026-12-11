package daw2a.gestioneventos.dto;

import daw2a.gestioneventos.dominio.Participante;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** DTO de salida de participantes: nunca expone {@code contrasenia}. */
@Getter
@AllArgsConstructor
public class ParticipanteResponseDTO {

    private final Long id;
    private final String nombre;
    private final String usuario;

    public static ParticipanteResponseDTO desde(Participante participante) {
        return new ParticipanteResponseDTO(
                participante.getId(),
                participante.getNombre(),
                participante.getUsuario());
    }
}
