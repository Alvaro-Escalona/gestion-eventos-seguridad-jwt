package daw2a.gestioneventos.dto;

import daw2a.gestioneventos.dominio.Organizador;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** DTO de salida de organizadores: evita exponer la entidad ni su colección de eventos. */
@Getter
@AllArgsConstructor
public class OrganizadorResponseDTO {

    private final Long id;
    private final String nombre;

    public static OrganizadorResponseDTO desde(Organizador organizador) {
        return new OrganizadorResponseDTO(organizador.getId(), organizador.getNombre());
    }
}
