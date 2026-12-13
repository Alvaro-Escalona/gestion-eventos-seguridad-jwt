# Informe — Parte B (Tareas 6 y 7)

> Practica "Gestion de Eventos — Seguridad JWT" (DAW, Desarrollo Web Entorno Servidor).
> Repositorio: https://github.com/Alvaro-Escalona/gestion-eventos-seguridad-jwt

---

## 1. Decisiones de seguridad (Parte A — ya entregada y verificada)

Resumidas aqui por contexto; son de la Parte A y se mantienen sin cambios.

- **Stateless**: `SessionCreationPolicy.STATELESS`. La API se consume desde Angular enviando un JWT en cada peticion (`Authorization: Bearer <token>`); no hay sesion de servidor.
- **JWT**: HS256 con jjwt 0.12.5, claims `sub`, `roles`, `jti`, `iat`, `exp`. Lista negra de `jti` en memoria para el logout (valida hasta el `exp` del token).
- **Roles**: `PARTICIPANTE` (lectura) y `ORGANIZADOR` (escritura). El registro abierto (`POST /auth/register`) otorga **siempre** `PARTICIPANTE` para evitar escalada de privilegios.
- **JwtFiltro como `@Bean`**: se pasa por parametro a `SecurityFilterChain` para evitar la dependencia circular de inyectarlo en el constructor de la propia configuracion.
- **Formato unico de error**: `ApiError` (`timestamp`, `status`, `error`, `message`, `path`) tanto en `SecurityConfig` (401/403 de la cadena de filtros) como en `ApiExceptionHandler` (400/401/403/404/409 de controladores).
- **CORS**: origen `http://localhost:4200`, metodos GET/POST/PUT/DELETE/OPTIONS/PATCH, cabeceras `Authorization`, `Content-Type`, `Accept`.
- **Endpoints protegidos**: `POST/PUT/DELETE` bajo `/api/v1` solo `ORGANIZADOR`; consultas y `/auth/me`, `/auth/logout` para cualquier autenticado. `/auth/login`, `/auth/register`, `/api-docs/**` son publicos.

---

## 2. Endpoints implementados

| Metodo | Ruta | Acceso | Respuestas |
|--------|------|--------|------------|
| POST | `/auth/register` | publico | 201, 400, 409 |
| POST | `/auth/login` | publico | 200, 400, 401 |
| GET | `/auth/me` | autenticado | 200, 401 |
| POST | `/auth/logout` | autenticado | 200, 401 |
| GET | `/api/v1/eventos` | autenticado (paginado) | 200, 401 |
| GET | `/api/v1/eventos/id/{id}` | autenticado | 200, 401, 404 |
| GET | `/api/v1/eventos/nombre/{nombre}` | autenticado | 200, 401, 404 |
| POST | `/api/v1/eventos` | ORGANIZADOR | 201, 400, 401, 403 |
| PUT | `/api/v1/eventos/{id}` | ORGANIZADOR | 200, 401, 403, 404 |
| PUT | `/api/v1/eventos/agregar-participante/{idEvento}/{idParticipante}` | ORGANIZADOR | 200*, 401, 403 |
| DELETE | `/api/v1/eventos/{id}` | ORGANIZADOR | 204, 401, 403, 404 |
| GET | `/api/v1/organizadores` | autenticado | 200, 401 |
| POST | `/api/v1/organizadores` | ORGANIZADOR | 201, 400, 401, 403 |
| GET | `/api/v1/participantes` | autenticado | 200, 401 |
| POST | `/api/v1/participantes` | ORGANIZADOR | 201, 400, 401, 403 |

\* `agregar-participante` delega en `EventoServicio.agregarParticipante`, que hoy devuelve `null` (TODO heredado del starter, fuera del alcance de la Parte A). El contrato documenta lo que devuelve hoy (200) sin inventar comportamiento.

---

## 3. Persistencia reproducible con Flyway (Tarea 6)

### Decisiones de diseño
- **`V1__esquema_inicial.sql`** = esquema original del starter: tablas `organizador`, `evento`, `participante` y secuencias `evento_seq`, `organizador_seq`, `sequence_participante`.
- **`V2__slice_seguridad_usuario.sql`** (opcion recomendada) = slice propio de la Parte B: tabla `usuario` + `usuario_seq` con `username`/`email` UNIQUE y `password`/`rol` NOT NULL. Esto demuestra la evolucion V1 → V2 y deja el `usuario` (anadido por la Parte A) como migracion propia del slice de seguridad.
- Las columnas respetan el mapeo JPA: `GenerationType.SEQUENCE` (no IDENTITY), `evento.organizador_id` admite NULL, `participante.evento_id` es NOT NULL, UNIQUE en `evento.nombre`, `organizador.nombre`, `participante.usuario`, `usuario.username`, `usuario.email`. Las secuencias de `evento`/`organizador`/`usuario` usan `INCREMENT BY 50` para coincidir con el `allocationSize` por defecto (50) de Hibernate; `sequence_participante` usa `INCREMENT BY 1` (`@SequenceGenerator(allocationSize = 1)`).
- **Nunca se edita una migracion aplicada**: solo se añaden versiones nuevas (`V1`, luego `V2`).

### Cambio de estrategia por perfil
- `dev`: `spring.jpa.hibernate.ddl-auto=validate`. Flyway crea y evoluciona el esquema; Hibernate solo valida que coincide con las entidades.
- `test`: `spring.flyway.enabled=true` y `spring.jpa.hibernate.ddl-auto=validate`. Hibernate ya no crea tablas en pruebas: **Flyway aplica `V1` y `V2` desde una base vacía y Hibernate valida el esquema contra las entidades**, de modo que cada ejecución de la suite comprueba también que las migraciones siguen cuadrando con el mapeo JPA.
- `prod`: `spring.jpa.hibernate.ddl-auto=none` y `spring.sql.init.mode=never`. Prohibido crear o actualizar el esquema con Hibernate en produccion.

### Verificacion realizada
1. **Desde cero**: arranque en `dev` → Flyway aplica `V1` y `V2` (`flyway_schema_history` en versión `v2`, 2 filas) → Hibernate `validate` no falla → contexto inicializado correctamente.
2. **Idempotencia**: segundo arranque → `migrationsExecuted = 0` (Flyway no reaplica).
3. **Perfil de pruebas**: 55 tests, 0 fallos con Flyway activo y `ddl-auto=validate` (ver seccion 5). Como el esquema de pruebas lo crea Flyway y no Hibernate, la suite valida en cada ejecucion que `V1` y `V2` coinciden con las entidades.

> Nota: un arranque completo `bootRun --profile dev` tambien ejecuta el `DataInitializer` de la Parte A, que seeda 16 eventos con titulos aleatorios de `faker.book().title()`. Dado que `evento.nombre` es UNIQUE (requisito del enunciado), una colision aleatoria de titulos puede hacer fallar el seeder. Esto es un comportamiento previo de la Parte A (independiente de Flyway) y no afecta a la validez de las migraciones ni a `validate`, que ya se verificaron por separado.

---

## 4. Contrato OpenAPI (Tarea 7)

- Archivo: `src/main/resources/static/api-docs/gestioneventos-v1.yaml` (OpenAPI 3.1.0), servido en `GET /api-docs/gestioneventos-v1.yaml` (ruta ya pública en `SecurityConfig`).
- Declara **todas** las operaciones de la seccion 2 con sus codigos de respuesta, parametros de ruta/query y cuerpos de petición/respuesta.
- `components.schemas`: `RegisterRequest`, `LoginRequest`, `AuthResponse`, `UsuarioResponse`, `EventoRequest`, `EventoResponse`, `PageEventoResponse`, `OrganizadorRequest`, `OrganizadorResponse`, `ParticipanteRequest`, `ParticipanteResponse`, `Rol`, `TipoEvento`, `ApiError`. **Nunca se expone la contrasena** (ni en `AuthResponse`, ni en `UsuarioResponse`, ni en `ParticipanteResponse`).
- `components.responses` reutilizables: `Unauthorized` (401), `Forbidden` (403), `BadRequest` (400), `NotFound` (404), `Conflict` (409), más respuestas de exito por endpoint.
- `security: - bearerAuth: []` a nivel global; `security: []` en `login` y `register` (publicos). `bearerAuth` tipo `http` / `bearer` / `JWT`.
- No se sustituye el contrato por capturas de Swagger UI (prohibido por el enunciado).

### Prueba de conformidad (MockMvc)
`src/test/java/daw2a/gestioneventos/web/ContratoOpenApiTest.java`:
1. **Flujo correcto**: `POST /auth/login` con credenciales validas → `200` con token; el contrato declara `/auth/login` con `security: []` (publico) y respuesta `200`.
2. **Error del slice**: `GET /api/v1/eventos` sin token → `401` con cuerpo `ApiError` (`status`, `error`, `message`, `path`); el contrato declara la seguridad global `bearerAuth` y la respuesta `401` en esa operación.

Se parsea el contrato con SnakeYAML (`org.yaml:snakeyaml:2.5`, ya en el classpath de pruebas) sin añadir dependencias.

---

## 5. Evidencia de las pruebas ejecutadas

Resultado de `.\gradlew.bat test`:

| | Valor |
|---|-------|
| Tests totales | **55** |
| Fallos | **0** |
| Baseline Parte A | 53 tests, 0 fallos (sin cambios) |
| Nuevas (Tarea 7) | 2 tests (`ContratoOpenApiTest`), 0 fallos |
| Perfil de pruebas | Flyway activo + `ddl-auto=validate` (las migraciones se aplican y validan en cada suite) |

Informe HTML: `build/reports/tests/test/index.html`.

Desglose relevante por clase (todos en verde):
- `daw2a.gestioneventos.web.AuthControladorTest` — login/register/me/logout, 200/400/401/409, sin password en respuestas.
- `daw2a.gestioneventos.web.SeguridadEndPointsTest` — 401 sin token, 403 de PARTICIPANTE en escritura, 200/201 de ORGANIZADOR en CRUD, CORS.
- `daw2a.gestioneventos.web.ContratoOpenApiTest` — conformidad OpenAPI (login 200 + 401 sin token contrastados con el YAML).
- Resto de clases (repositorios, servicios, controladores de eventos/organizadores/participantes): sin cambios, verdes.

Evidencia de entrega solicitada en `01-SeguridadJWT.md` (seccion *Entrega*):
- **Login**: `POST /auth/login` con `organizador/organizador123` → 200 y JWT (ver `AuthControladorTest.loginDevuelveTokenFirmado`).
- **`/auth/me`**: `GET /auth/me` con token → 200 con DTO sin password (ver `AuthControladorTest.meDevuelveElUsuarioSinPassword`).
- **CRUD con token de ORGANIZADOR**: `POST /api/v1/eventos` → 201 (ver `SeguridadEndPointsTest.crearEventoComoOrganizadorDevuelve201`).
- **403 de PARTICIPANTE**: `POST /api/v1/eventos` con token de PARTICIPANTE → 403 (ver `SeguridadEndPointsTest.crearEventoComoParticipanteDevuelve403`).

Todas las pruebas anteriores se ejecutan con el perfil `test` (`spring.flyway.enabled=true` + `ddl-auto=validate`) y pasan.

---

## 6. Declaracion de uso de IA

Pendiente: la plantilla esta en `00-recursos-comunes/plantillas/` y **no viene en el ZIP descargado**; hay que bajarsela del aula virtual y cumplimentarla de forma concreta y verificable (herramienta usada, para que exactamente, y lo revisado/entendido tras usarla). Es obligatoria y vale el 10 % de la nota; usar IA sin declararla es falta de honestidad academica.

---

## 7. Checklist final

- [x] `V1__esquema_inicial.sql` y `V2__slice_seguridad_usuario.sql` en `src/main/resources/db/migration`
- [x] `dev` con `ddl-auto=validate`; `prod` sin `ddl-auto` que cree/actualice esquema
- [x] Perfil `test` con Flyway activo y `ddl-auto=validate` → 55 tests, 0 fallos (la suite valida las migraciones contra las entidades)
- [x] Arranque desde cero con Flyway + `validate` OK (2 migraciones aplicadas, historial en v2, `validate` no falla)
- [x] Segundo arranque sin migraciones nuevas (idempotencia)
- [x] `gestioneventos-v1.yaml` completo: paths, schemas, `bearerAuth`, respuestas de error
- [x] Prueba MockMvc de conformidad (flujo OK + error 401) en verde
- [x] `docs/INFORME.md` con decisiones, endpoints y evidencia de pruebas
- [ ] Declaracion de IA cumplimentada con la plantilla del aula virtual (pendiente de descarga)
- [x] Commits separados por tarea y push a `origin/master`
- [x] `tarea.md` no se sube (esta en `.gitignore`)
