package daw2a.gestioneventos.dominio;

import jakarta.persistence.*;
import lombok.*;

/**
 * Usuario de la API: credenciales para el login JWT.
 *
 * <p>La contraseña se almacena <strong>siempre</strong> hasheada con BCrypt;
 * nunca se devuelve en ninguna respuesta (se usa un DTO de salida).</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "usuario",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_usuario_username", columnNames = "username"),
                @UniqueConstraint(name = "uk_usuario_email", columnNames = "email")
        }
)
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Column(nullable = false, length = 50)
    private String username;

    @Column(nullable = false, length = 120)
    private String email;

    /** Hash BCrypt de la contraseña. Nunca se expone. */
    @Column(nullable = false, length = 100)
    private String password;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Rol rol;
}
