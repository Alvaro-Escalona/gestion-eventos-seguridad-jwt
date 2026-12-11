package daw2a.gestioneventos.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** DTO de entrada para {@code POST /api/v1/organizadores}. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrganizadorRequestDTO {

    @NotBlank(message = "El nombre del organizador es obligatorio")
    private String nombre;
}
