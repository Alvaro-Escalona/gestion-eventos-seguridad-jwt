package daw2a.gestioneventos.web;

import daw2a.gestioneventos.dominio.Organizador;
import daw2a.gestioneventos.dto.OrganizadorRequestDTO;
import daw2a.gestioneventos.dto.OrganizadorResponseDTO;
import daw2a.gestioneventos.servicio.OrganizadorServicio;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * API de organizadores. La entidad nunca sale ni entra por HTTP: se usan
 * {@link OrganizadorRequestDTO} / {@link OrganizadorResponseDTO}.
 */
@RequestMapping("/api/v1/organizadores")
@RestController
public class OrganizadorControlador {

    private final OrganizadorServicio organizadorServicio;

    public OrganizadorControlador(OrganizadorServicio organizadorServicio) {
        this.organizadorServicio = organizadorServicio;
    }

    @GetMapping
    public ResponseEntity<List<OrganizadorResponseDTO>> listar() {
        List<OrganizadorResponseDTO> organizadores = organizadorServicio.listarOrganizadores()
                .stream()
                .map(OrganizadorResponseDTO::desde)
                .toList();
        return ResponseEntity.ok(organizadores);
    }

    @PostMapping
    public ResponseEntity<OrganizadorResponseDTO> crear(@Valid @RequestBody OrganizadorRequestDTO datos) {
        Organizador entidad = Organizador.builder()
                .nombre(datos.getNombre())
                .build();

        Organizador creado = organizadorServicio.crearOrganizador(entidad);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(OrganizadorResponseDTO.desde(creado));
    }
}
