package daw2a.gestioneventos.web;

import daw2a.gestioneventos.dominio.Participante;
import daw2a.gestioneventos.dto.ParticipanteRequestDTO;
import daw2a.gestioneventos.dto.ParticipanteResponseDTO;
import daw2a.gestioneventos.servicio.ParticipanteServicio;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * API de participantes. La entidad nunca sale ni entra por HTTP: se usan
 * {@link ParticipanteRequestDTO} / {@link ParticipanteResponseDTO}, y la
 * contraseña jamás aparece en la respuesta.
 */
@RestController
@RequestMapping("/api/v1/participantes")
public class ParticipanteControlador {

    private final ParticipanteServicio participanteServicio;

    public ParticipanteControlador(ParticipanteServicio participanteServicio) {
        this.participanteServicio = participanteServicio;
    }

    @GetMapping
    public ResponseEntity<List<ParticipanteResponseDTO>> listar() {
        List<ParticipanteResponseDTO> participantes = participanteServicio.listarParticipantes()
                .stream()
                .map(ParticipanteResponseDTO::desde)
                .toList();
        return ResponseEntity.ok(participantes);
    }

    @PostMapping
    public ResponseEntity<ParticipanteResponseDTO> crear(@Valid @RequestBody ParticipanteRequestDTO datos) {
        Participante entidad = Participante.builder()
                .nombre(datos.getNombre())
                .usuario(datos.getUsuario())
                .contrasenia(datos.getContrasenia())
                .build();

        Participante creado = participanteServicio.crearParticipante(entidad);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ParticipanteResponseDTO.desde(creado));
    }
}
