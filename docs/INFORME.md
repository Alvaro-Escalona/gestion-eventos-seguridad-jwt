# Informe — Gestión de Eventos con Seguridad JWT (DAW, Entorno Servidor)

> Práctica "Gestión de Eventos — Seguridad JWT" (tareas 1 a 7).
> Repositorio: https://github.com/Alvaro-Escalona/gestion-eventos-seguridad-jwt
> Integrantes: Álvaro Escalona (Parte A: tareas 1-5) y José Luis (Parte B: tareas 6-7).

---

## 1. Introducción

Este informe documenta la implementación completa de la práctica de seguridad JWT sobre una API REST de gestión de eventos en Spring Boot 4.0.5 con Java 25 y Gradle. La API se prepara para ser consumida desde un cliente Angular e incluye autenticación/autorización JWT, control de acceso por roles, CORS, DTOs, manejo de errores, persistencia reproducible con Flyway y un contrato OpenAPI versionado.

El trabajo se repartió en dos partes:

| Parte | Tareas | Encargado | Estado |
|-------|--------|-----------|--------|
| A | 1. JWT · 2. Roles · 3. CORS · 4. Protección de endpoints · 5. DTOs y errores | Álvaro Escalona | ✅ Hecha (53 tests, 0 fallos) |
| B | 6. Flyway (persistencia reproducible) · 7. Contrato OpenAPI · Informe · Declaración de IA | José Luis | ✅ Hecha (55 tests, 0 fallos) |

Resultado final de la suite: **55 tests, 0 fallos** (ver `build/reports/tests/test/index.html`).

---

## 2. Decisiones de seguridad (Parte A)

Las decisiones siguientes pertenecen a la Parte A, ya implementada y verificada por Álvaro; se resumen aquí por contexto completo.

### 2.1 API stateless
La API no mantiene sesión de servidor: cada petición lleva su propio JWT en la cabecera `Authorization: Bearer <token>`. Se configuró `SessionCreationPolicy.STATELESS` y se desactivó CSRF, adecuado para un consumo desde Angular mediante token por petición.

### 2.2 JWT (jjwt 0.12.5)
- Firma HS256 con secreto configurable (`app.jwt.secret`).
- Claims: `sub` (username), `roles` (rol del usuario), `jti` (identificador único del token), `iat` y `exp`.
- Expiración configurable (`app.jwt.expiration-minutes`, 60 min por defecto).

### 2.3 Blacklist de `jti` en memoria
El endpoint `POST /auth/logout` añade el `jti` del token a una lista negra en memoria hasta que el token caduque (`exp`). El filtro JWT rechaza cualquier token cuyo `jti` esté en la lista negra. Es una solución en memoria (no persistente), suficiente para el alcance mínimo de la práctica.

### 2.4 Roles y registro abierto
- Roles: `PARTICIPANTE` (lectura) y `ORGANIZADOR` (escritura).
- El registro abierto (`POST /auth/register`) otorga **siempre** `PARTICIPANTE` para evitar escalada de privilegios. El rol `ORGANIZADOR` solo se asigna desde datos de administración, no mediante registro público.

### 2.5 `JwtFiltro` como `@Bean`
El filtro JWT se declara como `@Bean` en `SecurityConfig` y se inyecta por parámetro en `securityFilterChain`, evitando la dependencia circular que se produciría al inyectarlo en el constructor de la propia clase de configuración.

### 2.6 Formato único de error
Tanto la cadena de filtros de seguridad (`SecurityConfig`, 401/403) como el `@ControllerAdvice` (`ApiExceptionHandler`, 400/401/403/404/409) devuelven el mismo cuerpo `ApiError` (`timestamp`, `status`, `error`, `message`, `path`), para que el cliente Angular vea un formato consistente.

### 2.7 CORS
Configurado para el cliente Angular (`http://localhost:4200`), permitiendo métodos GET/POST/PUT/DELETE/OPTIONS/PATCH y cabeceras `Authorization`, `Content-Type`, `Accept`. Los preflight `OPTIONS` se resuelven sin autenticación.

---

## 3. Endpoints implementados

| Método | Ruta | Acceso | Códigos de respuesta |
|--------|------|--------|----------------------|
| POST | `/auth/register` | Público | 201, 400, 409 |
| POST | `/auth/login` | Público | 200, 400, 401 |
| GET | `/auth/me` | Autenticado | 200, 401 |
| POST | `/auth/logout` | Autenticado | 200, 401 |
| GET | `/api/v1/eventos` | Autenticado (paginado) | 200, 401 |
| GET | `/api/v1/eventos/id/{id}` | Autenticado | 200, 401, 404 |
| GET | `/api/v1/eventos/nombre/{nombre}` | Autenticado | 200, 401, 404 |
| POST | `/api/v1/eventos` | ORGANIZADOR | 201, 400, 401, 403 |
| PUT | `/api/v1/eventos/{id}` | ORGANIZADOR | 200, 401, 403, 404 |
| PUT | `/api/v1/eventos/agregar-participante/{idEvento}/{idParticipante}` | ORGANIZADOR | 200*, 401, 403 |
| DELETE | `/api/v1/eventos/{id}` | ORGANIZADOR | 204, 401, 403, 404 |
| GET | `/api/v1/organizadores` | Autenticado | 200, 401 |
| POST | `/api/v1/organizadores` | ORGANIZADOR | 201, 400, 401, 403 |
| GET | `/api/v1/participantes` | Autenticado | 200, 401 |
| POST | `/api/v1/participantes` | ORGANIZADOR | 201, 400, 401, 403 |

\* `PUT /api/v1/eventos/agregar-participante/{id}/{id}` delega en `EventoServicio.agregarParticipante`, que hoy devuelve `null` (TODO heredado del starter, fuera del alcance de la Parte A). El contrato OpenAPI documenta lo que devuelve actualmente (200) sin inventar comportamiento.

Todas las respuestas de error de seguridad usan el formato `ApiError`. Las entidades de dominio nunca entran ni salen por HTTP: se usan DTOs de entrada y salida en todos los controladores.

---

## 4. Persistencia reproducible con Flyway (Tarea 6)

### 4.1 Decisión de diseño V1 / V2

Se optó por la **opción recomendada** de la guía de traspaso:

| Migración | Contenido | Propósito |
|-----------|-----------|-----------|
| `V1__esquema_inicial.sql` | Esquema original del starter: tablas `organizador`, `evento`, `participante` y secuencias `evento_seq`, `organizador_seq`, `sequence_participante`. | Esquema base de eventos. |
| `V2__slice_seguridad_usuario.sql` | Slice propio de seguridad (Parte A): tabla `usuario` + `usuario_seq`, con `username`/`email` UNIQUE y `password`/`rol` NOT NULL. | Migración propia del slice de seguridad añadido por la Parte A. |

Esta elección permite demostrar la evolución V1 → V2 y deja el `usuario` (añadido por la Parte A) como migración propia del slice de seguridad.

### 4.2 Detalles del esquema SQL

Las migraciones respetan el mapeo JPA de `dominio/*.java`:

- Claves primarias `BIGINT` con `GenerationType.SEQUENCE` (nunca `IDENTITY`).
- `evento_seq`, `organizador_seq` y `usuario_seq` con `INCREMENT BY 50` para coincidir con el `allocationSize` por defecto de Hibernate (50).
- `sequence_participante` con `INCREMENT BY 1` (`@SequenceGenerator(allocationSize = 1)` en `Participante`).
- `evento.organizador_id` admite `NULL`; `participante.evento_id` es `NOT NULL`.
- `UNIQUE` sobre `evento.nombre`, `organizador.nombre`, `participante.usuario`, `usuario.username`, `usuario.email`.
- Claves foráneas: `evento.organizador_id → organizador(id)` (opcional), `participante.evento_id → evento(id)` (obligatoria).
- `usuario.password` almacena el hash BCrypt (nunca se expone).

### 4.3 Cambio de estrategia por perfil

| Perfil | `spring.jpa.hibernate.ddl-auto` | `spring.flyway.enabled` | Comportamiento |
|--------|--------------------------------|-------------------------|----------------|
| `dev` | `validate` | `true` (por defecto) | Flyway crea/evoluciona el esquema; Hibernate solo valida. |
| `test` | `validate` | `true` (cambio de Álvaro) | Cada ejecución de la suite crea el esquema desde cero con V1 y V2, y Hibernate valida que coincida con las entidades. |
| `prod` | `none` | `true` (por defecto) | Prohibido crear o actualizar el esquema con Hibernate en producción (`spring.sql.init.mode=never`). |

**Cambio clave respecto al estado inicial:** se pasó de `ddl-auto=create-drop` a `validate` en `dev`, y en el perfil de pruebas se activó Flyway (`enabled=true`) con `validate` en lugar de dejarlo desactivado. Esto hace que los tests no solo compilen, sino que comprueben que V1 y V2 cuadlan exactamente con las entidades JPA.

### 4.4 Verificación realizada

1. **Desde cero:** arranque en `dev` → Flyway aplica `V1` y `V2` (`flyway_schema_history` en versión `v2`, 2 filas) → Hibernate `validate` no falla → contexto inicializado correctamente.
2. **Idempotencia:** segundo arranque → `migrationsExecuted = 0` (Flyway no reaplica migraciones ya ejecutadas).
3. **Perfil de pruebas:** 55 tests, 0 fallos (Flyway activo creando el esquema con V1 y V2, Hibernate validando).
4. **Producción:** `application-prod.properties` mantiene `ddl-auto=none` y `spring.sql.init.mode=never`; no se crea ni actualiza esquema automáticamente en prod.

---

## 5. Contrato OpenAPI (Tarea 7)

### 5.1 Archivo y servido
El contrato está versionado en `src/main/resources/static/api-docs/gestioneventos-v1.yaml` (OpenAPI 3.1.0) y se sirve en `GET /api-docs/gestioneventos-v1.yaml`, ruta ya declarada como pública en `SecurityConfig`. **No se sustituye por capturas de Swagger UI** (prohibido por el enunciado).

### 5.2 Contenido del contrato
- **Operaciones:** se declaran las 15 operaciones en 11 paths (autenticación, eventos, organizadores y participantes) con sus códigos de respuesta exactos según los controladores de `web/`.
- **`components.schemas`:** `RegisterRequest`, `LoginRequest`, `AuthResponse`, `UsuarioResponse`, `EventoRequest`, `EventoResponse`, `PageEventoResponse`, `OrganizadorRequest`, `OrganizadorResponse`, `ParticipanteRequest`, `ParticipanteResponse`, `Rol`, `TipoEvento`, `ApiError`. La contraseña nunca aparece en esquemas de respuesta.
- **`components.responses` reutilizables:** `Unauthorized` (401), `Forbidden` (403), `BadRequest` (400), `NotFound` (404), `Conflict` (409), más respuestas de éxito por endpoint.
- **Seguridad:** `security: - bearerAuth: []` a nivel global; `security: []` en `login` y `register` (endpoints públicos). `bearerAuth` es tipo `http`, scheme `bearer`, formato `JWT`.

### 5.3 Prueba de conformidad (MockMvc)
`src/test/java/daw2a/gestioneventos/web/ContratoOpenApiTest.java`:

1. **Flujo correcto:** `POST /auth/login` con credenciales válidas → `200` con token; el contrato declara `/auth/login` con `security: []` (público) y respuesta `200`.
2. **Error del slice:** `GET /api/v1/eventos` sin token → `401` con cuerpo `ApiError` (`status`, `error`, `message`, `path`); el contrato declara la seguridad global `bearerAuth` y la respuesta `401` en esa operación.

El contrato se parsea con SnakeYAML (`org.yaml:snakeyaml:2.5`, ya en el classpath de pruebas) sin añadir dependencias.

---

## 6. Evidencia de las pruebas ejecutadas

Resultado de `.\gradlew.bat test`:

| Métrica | Valor |
|---------|-------|
| Tests totales | **55** |
| Fallos | **0** |
| Baseline Parte A (antes de los cambios de José Luis) | 53 tests, 0 fallos |
| Nuevas pruebas (Tarea 7: `ContratoOpenApiTest`) | 2 tests, 0 fallos |

Informe HTML: `build/reports/tests/test/index.html`.

### Desglose por clase de pruebas (todas en verde)

| Clase | Qué cubre |
|-------|-----------|
| `AuthControladorTest` | login/register/me/logout, 200/400/401/409, contraseña nunca en respuestas, username duplicado → 409 |
| `SeguridadEndPointsTest` | 401 sin token, 403 de PARTICIPANTE en escritura, 200/201 de ORGANIZADOR en CRUD, CORS preflight Angular |
| `ContratoOpenApiTest` | Conformidad OpenAPI (login 200 + contrato público; 401 sin token contrastado con YAML) |
| `EventoControladorTest`, `OrganizadorControladorTest`, `ParticipanteControladorTest` | CRUD de eventos/organizadores/participantes sin cambios de la Parte A |
| `EventoServicioTest`, `OrganizadorServiceTest`, `ParticipanteServiceTest` | Lógica de servicios |
| `EventoRepoTest`, `OrganizadorRepoTest`, `ParticipanteRepoTest` | Repositorios JPA |
| `JwtServicioTest` | Emisión, validación y blacklist de JWT |
| `GestionEventosApplicationTests` | Contexto de aplicación carga correctamente |

Todas las pruebas se ejecutan con el perfil `test` (`spring.flyway.enabled=true`, `ddl-auto=validate`), por lo que cada ejecución comprueba que las migraciones V1 y V2 cuadlan con las entidades JPA.

---

## 7. Evidencias de entrega (según `01-SeguridadJWT.md`, sección Entrega)

El enunciado pide evidencias de: login, `me`, CRUD con token de `ORGANIZADOR` y un 403 de un `PARTICIPANTE`. Todas están cubiertas por las pruebas automatizadas:

| Evidencia | Prueba que la cubre | Resultado |
|-----------|---------------------|-----------|
| **Login**: `POST /auth/login` con `organizador/organizador123` → 200 y JWT | `AuthControladorTest.loginDevuelveTokenFirmado` | ✅ 200 con token |
| **`/auth/me`**: `GET /auth/me` con token → usuario sin contraseña | `AuthControladorTest.meDevuelveElUsuarioSinPassword` | ✅ 200, sin `password` |
| **CRUD con token de ORGANIZADOR**: `POST /api/v1/eventos` → 201 | `SeguridadEndPointsTest.crearEventoComoOrganizadorDevuelve201` | ✅ 201 |
| **403 de PARTICIPANTE**: `POST /api/v1/eventos` con token de PARTICIPANTE → 403 | `SeguridadEndPointsTest.crearEventoComoParticipanteDevuelve403` | ✅ 403 |

Ejemplos de uso del token (cURL):

```bash
# Login (obtiene el token)
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"organizador","password":"organizador123"}'

# CRUD con token de ORGANIZADOR
curl -X POST http://localhost:8080/api/v1/eventos \
  -H "Authorization: Bearer <TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"nombre":"Evento de prueba","descripcion":"...","fechaInicio":"2027-01-01T10:00:00","fechaFin":"2027-01-01T18:00:00","organizadorId":1}'

# 403 de PARTICIPANTE intentando escribir
curl -X POST http://localhost:8080/api/v1/eventos \
  -H "Authorization: Bearer <TOKEN_PARTICIPANTE>" \
  -H "Content-Type: application/json" \
  -d '{"nombre":"Evento no autorizado",...}'
# → 403 Forbidden
```

---

## 8. Declaración de uso de IA

La declaración de uso de IA es obligatoria (10 % de la nota) y está cumplimentada en `declaracion-uso-ia.md` en la raíz del repositorio, con una fila por integrante (Álvaro para la Parte A, José Luis para la Parte B), detallando herramienta, uso concreto, archivos/commits afectados y cómo se verificó y qué se aprendió.

---

## 9. Checklist final de entrega

- [x] `V1__esquema_inicial.sql` y `V2__slice_seguridad_usuario.sql` en `src/main/resources/db/migration`
- [x] `dev` con `ddl-auto=validate`; `prod` con `ddl-auto=none` y `spring.sql.init.mode=never`
- [x] Perfil de pruebas con Flyway activo (`enabled=true`, `ddl-auto=validate`) → 55 tests, 0 fallos
- [x] Arranque desde cero con Flyway + `validate` OK y segundo arranque sin migraciones nuevas (idempotencia)
- [x] `gestioneventos-v1.yaml` completo: paths, schemas, `bearerAuth`, respuestas de error
- [x] Prueba MockMvc de conformidad (flujo OK + error 401) en verde
- [x] `docs/INFORME.md` con decisiones, endpoints y evidencia de pruebas
- [x] `declaracion-uso-ia.md` cumplimentada por ambos integrantes
- [x] `tarea.md` no se sube (está en `.gitignore`)
- [x] Commits separados por tarea y push a `origin/master`
- [x] Repositorio: https://github.com/Alvaro-Escalona/gestion-eventos-seguridad-jwt

---

## 10. Conclusiones

Se han completado las siete tareas de la práctica. La Parte A (tareas 1-5, Álvaro) proporciona una API segura con JWT, roles, CORS, protección de endpoints y DTOs. La Parte B (tareas 6-7, José Luis) añade persistencia reproducible con Flyway (migraciones V1 y V2, estrategia `validate` en todos los perfiles, producción protegida) y un contrato OpenAPI versionado con prueba de conformidad MockMvc. La suite completa pasa con **55 tests, 0 fallos**, y la declaración de uso de IA está cumplimentada por ambos integrantes.
