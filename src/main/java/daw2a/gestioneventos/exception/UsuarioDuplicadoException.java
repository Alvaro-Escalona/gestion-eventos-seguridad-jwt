package daw2a.gestioneventos.exception;

/** Se lanza al registrarse con un username o email que ya existe (409). */
public class UsuarioDuplicadoException extends RuntimeException {

    public UsuarioDuplicadoException(String mensaje) {
        super(mensaje);
    }
}
