package daw2a.gestioneventos.dominio;

/**
 * Roles de la aplicación. Se guardan como texto ({@code @Enumerated(STRING)})
 * y viajan dentro del JWT en el claim {@code roles}.
 */
public enum Rol {
    /** Usuario de consulta: puede leer la API, pero no modificarla. */
    PARTICIPANTE,
    /** Puede crear, editar y borrar eventos y organizadores. */
    ORGANIZADOR
}
