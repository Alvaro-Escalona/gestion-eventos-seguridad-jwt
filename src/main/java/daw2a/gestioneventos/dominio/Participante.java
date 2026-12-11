package daw2a.gestioneventos.dominio;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
public class Participante {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    @SequenceGenerator(name = "sequence_participante", allocationSize = 1)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false, unique = true)
    @Size(min=6,max=15)
    private String usuario;

    @Column(nullable = false)
    // Sin @JsonIgnore: la contraseña sí debe poder viajar en la petición de
    // alta (POST /api/v1/participantes). Ninguna respuesta serializa esta
    // entidad, porque los controladores devuelven DTOs (ParticipanteResponseDTO
    // no incluye la contraseña), de modo que nunca se expone.
    private String contrasenia;

    @ManyToOne
    @JoinColumn(nullable = false,name= "evento_id")
    @JsonBackReference
    private Evento evento;

}
