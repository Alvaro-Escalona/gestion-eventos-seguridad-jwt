package daw2a.gestioneventos.servicio;

import daw2a.gestioneventos.dominio.Usuario;
import daw2a.gestioneventos.repo.UsuarioRepo;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Traduce un {@link Usuario} de la base de datos a un {@link UserDetails}
 * de Spring Security. Lo usa el filtro JWT para reconstruir la autenticación
 * en cada petición.
 */
@Service
public class UsuarioDetailsService implements UserDetailsService {

    private final UsuarioRepo usuarioRepo;

    public UsuarioDetailsService(UsuarioRepo usuarioRepo) {
        this.usuarioRepo = usuarioRepo;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Usuario usuario = usuarioRepo.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException(
                        "No existe ningún usuario con nombre " + username));

        return User.withUsername(usuario.getUsername())
                .password(usuario.getPassword())
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getRol().name())))
                .disabled(false)
                .build();
    }
}
