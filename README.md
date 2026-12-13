# Gestión de Eventos — API REST segura con JWT

API REST de gestión de eventos, organizadores y participantes construida con
**Spring Boot 4.0.5**, **Java 25** y **Gradle 9.1**. Además de la API original,
incorpora autenticación y autorización **JWT** con Spring Security, control de
acceso por roles y CORS para un cliente Angular.

---

## 1. Seguridad aplicada

| Aspecto | Implementación |
|---------|----------------|
| Contraseñas | Hash **BCrypt** (`BCryptPasswordEncoder`), nunca en claro ni en respuestas |
| Token | **JWT firmado con HS256** (jjwt 0.12.5), caducidad de 60 min |
| Claims | `sub` (username), `roles`, `jti`, `iat`, `exp` |
| Sesión | **Stateless**: sin cookies ni sesión de servidor; cada petición valida su propio token |
| Filtro | `JwtFiltro` valida firma, caducidad y que el `jti` no esté revocado, y construye la `Authentication` a partir del `UserDetailsService` |
| Logout | Añade el `jti` a una **lista de tokens revocados en memoria** hasta que el token caduque |
| CORS | `CorsConfigurationSource` en `SecurityConfig`, restringido a los orígenes de `app.cors.allowed-origins` |
| Errores | `401` (sin token / token inválido) y `403` (rol insuficiente) con el mismo cuerpo `ApiError` que el resto de la API |

### Roles

| Rol | Permisos |
|-----|----------|
| `ORGANIZADOR` | Lectura **y escritura** (crear, editar, borrar) |
| `PARTICIPANTE` | **Solo lectura** de la API; escritura → `403` |

> El registro abierto (`/auth/register`) otorga **siempre** `PARTICIPANTE`:
> aceptar un rol enviado por el cliente sería una escalada de privilegios.
> El rol `ORGANIZADOR` se asigna desde datos (ver `DataInitializer`).

### Rutas públicas y protegidas

| Acceso | Rutas |
|--------|-------|
| **Público** | `POST /auth/login`, `POST /auth/register`, `GET /api-docs/**`, `GET /h2-console/**`, `OPTIONS /**` (preflight CORS) |
| **Autenticado** (cualquier rol) | `GET /api/v1/**`, `GET /auth/me`, `POST /auth/logout` |
| **Solo `ORGANIZADOR`** | `POST`, `PUT`, `DELETE` bajo `/api/v1/**` |

---

## 2. Arrancar en local

Necesitas un **JDK 25**. Comprueba `java -version` y ejecuta los comandos desde
la raíz del proyecto (la que contiene `build.gradle`). Usa el wrapper incluido:
no hace falta instalar Gradle ni PostgreSQL.

```bash
bash gradlew test
bash gradlew bootRun --args='--spring.profiles.active=dev --server.address=127.0.0.1'
```

En Windows, usa `.\gradlew.bat` en lugar de `bash gradlew`. En IntelliJ,
selecciona JDK 25 también como JVM de Gradle.

El perfil `dev` usa **H2 en memoria** y siembra dos usuarios de prueba:

| Username | Contraseña | Rol |
|----------|------------|-----|
| `organizador` | `organizador123` | `ORGANIZADOR` |
| `participante` | `participante123` | `PARTICIPANTE` |

> **Ejecuta la API solo en local y no introduzcas datos reales.**
> `app.jwt.secret` en `application.properties` es un valor de desarrollo;
> en producción se inyecta con la variable de entorno `APP_JWT_SECRET`.

### De dónde salen las tablas

Las tablas **no las crea Hibernate**: las crea **Flyway** al arrancar, aplicando
[`V1__esquema_inicial.sql`](src/main/resources/db/migration/V1__esquema_inicial.sql)
y
[`V2__slice_seguridad_usuario.sql`](src/main/resources/db/migration/V2__slice_seguridad_usuario.sql).
El perfil `dev` usa `spring.jpa.hibernate.ddl-auto=validate`, de modo que
Hibernate solo comprueba que el esquema migrado coincide con las entidades. En
`prod` es `ddl-auto=none`: **nunca** se crea ni se actualiza el esquema desde
JPA. Ver la [guía de migraciones](MIGRACIONES-FLYWAY.md).

### Dónde se configura CORS

- **Propiedad**: `app.cors.allowed-origins` en
  [`src/main/resources/application.properties`](src/main/resources/application.properties)
  (por defecto `http://localhost:4200`, separados por coma).
- **Aplicación**: `SecurityConfig.corsConfigurationSource()` en
  [`src/main/java/daw2a/gestioneventos/config/SecurityConfig.java`].
  Permite métodos `GET, POST, PUT, DELETE, PATCH, OPTIONS`, cabeceras
  `Authorization, Content-Type, Accept` y expone `Authorization`.

---

## 3. Endpoints de autenticación

Los cuatro están bajo `/auth`. Ninguna respuesta incluye la contraseña.

### `POST /auth/register` — público

```json
{ "username": "nuevo", "email": "nuevo@ejemplo.com", "password": "clave12345" }
```

`201 Created`:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "type": "Bearer",
  "expiresIn": 3600,
  "username": "nuevo",
  "rol": "PARTICIPANTE"
}
```

Errores: `400` (validación de campos), `409` (username o email ya existen).

### `POST /auth/login` — público

```json
{ "username": "organizador", "password": "organizador123" }
```

`200 OK` con el mismo cuerpo anterior (`rol: "ORGANIZADOR"`).
Error: `401` si las credenciales son incorrectas.

### `GET /auth/me` — autenticado

```http
GET /auth/me HTTP/1.1
Authorization: Bearer <token>
```

`200 OK`:

```json
{ "id": 1, "username": "organizador", "email": "organizador@ejemplo.com", "rol": "ORGANIZADOR" }
```

Error: `401` sin token o con token inválido/caducado/revocado.

### `POST /auth/logout` — autenticado

```http
POST /auth/logout HTTP/1.1
Authorization: Bearer <token>
```

`200 OK`:

```json
{ "message": "Sesión cerrada: el token deja de ser válido", "tokensRevocados": "1" }
```

El `jti` del token queda en la lista de revocados hasta que el propio token
caduque; a partir de ese momento cualquier petición con él responde `401`.

---

## 4. Usar el token en las peticiones

Guarda el `token` devuelto por `login` y añádelo a cada petición protegida:

```http
GET /api/v1/eventos?page=0&size=2 HTTP/1.1
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...
Accept: application/json
```

Con [HTTPie](https://httpie.io):

```bash
http GET http://127.0.0.1:8080/api/v1/eventos page==0 size==2 sort==id,asc \
  Authorization:"Bearer $TOKEN"
```

En **Insomnia** o **Postman**: pestaña *Headers* → `Authorization` →
`Bearer <token>`. Sin cabecera la API responde `401`; con un token de
`PARTICIPANTE` sobre un `POST`/`PUT`/`DELETE` responde `403`.

### Ejemplo completo

```bash
# 1. Login
TOKEN=$(curl -s -X POST http://127.0.0.1:8080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"organizador","password":"organizador123"}' | jq -r .token)

# 2. Consulta autenticada
curl -s "http://127.0.0.1:8080/api/v1/eventos?page=0&size=2" \
  -H "Authorization: Bearer $TOKEN"

# 3. Creación (solo ORGANIZADOR)
curl -s -X POST http://127.0.0.1:8080/api/v1/eventos \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"nombre":"Concierto","descripcion":"Prueba","fechaInicio":"2030-01-01T10:00:00","fechaFin":"2030-01-01T18:00:00","organizadorId":1}'

# 4. Logout: el token deja de ser válido en servidor
curl -s -X POST http://127.0.0.1:8080/auth/logout -H "Authorization: Bearer $TOKEN"
```

---

## 5. Formato de error

Todos los errores (incluidos `401` y `403` de seguridad) usan el mismo cuerpo:

```json
{
  "timestamp": "2026-12-11T12:00:00",
  "status": 403,
  "error": "Forbidden",
  "message": "Tu rol no tiene permiso para realizar esta operación",
  "path": "/api/v1/eventos"
}
```

| Código | Cuándo |
|--------|--------|
| `400` | Body que no cumple `@Valid` en los DTO |
| `401` | Sin token, token falsificado, caducado o revocado; login con contraseña incorrecta |
| `403` | Token válido pero el rol no permite la operación |
| `404` | Evento u organizador inexistente |
| `409` | Username/email duplicado, evento duplicado |

---

## 6. Estructura del proyecto

```
src/main/java/daw2a/gestioneventos/
├── config/      SecurityConfig, JwtFiltro, DataInitializer
├── dominio/     Evento, Organizador, Participante, Usuario, Rol
├── dto/         *RequestDTO / *ResponseDTO (las entidades nunca salen por HTTP)
├── exception/   ApiExceptionHandler + excepciones de dominio
├── mapper/      EventoMapper
├── repo/        Repositorios JPA (UsuarioRepo, EventoRepo, ...)
├── servicio/    JwtServicio, UsuarioDetailsService, *Servicio
└── web/         AuthControlador + controladores de la API
```

---

## 7. Tests

```bash
bash gradlew test
```

**55 pruebas, 0 fallos.** Las 22 pruebas originales siguen en verde y se
añaden 33 nuevas:

| Clase | Nº | Qué comprueba |
|--------|----|---------------|
| `JwtServicioTest` | 14 | Claims `sub`/`roles`/`jti`/`iat`/`exp`, rechazo de firma ajena y token manipulado, caducidad, blacklist del logout, secreto corto |
| `AuthControladorTest` | 8 | Register/login/me/logout, `400`/`401`/`409`, y que el registro **nunca** otorga `ORGANIZADOR` |
| `SeguridadEndPointsTest` | 9 | `401` sin token o con token falsificado, `403` escribiendo como `PARTICIPANTE`, `201` como `ORGANIZADOR`, CORS preflight permitido/rechazado |
| `ContratoOpenApiTest` | 2 | Conformidad del contrato OpenAPI: `login` → `200` con `security: []` y `GET /api/v1/eventos` sin token → `401` con cuerpo `ApiError`, contrastados con el YAML |

En el perfil de pruebas **Flyway está activo con `ddl-auto=validate`**, así que
cada ejecución de la suite crea el esquema desde cero con las migraciones y
comprueba que cuadran con las entidades.

---

## 8. Notas sobre extras

- **Blacklist persistente**: la implementada está **en memoria** (`jti` →
  caducidad), que es el mínimo exigido. Persistirla en una tabla
  `revoked_tokens` con limpieza programada es ampliación.
- **Refresh tokens**: no implementados (opcional en el enunciado).
- **HTTPS local / Swagger UI / Actuator**: no implementados en esta entrega.
  Las rutas `/api-docs/**` ya están reservadas como públicas en
  `SecurityConfig` para poder añadirlas sin romper la cadena de seguridad.
- **Flyway y contrato OpenAPI**: implementados (tareas 6 y 7). El esquema lo
  crean las migraciones `V1__esquema_inicial.sql` y
  `V2__slice_seguridad_usuario.sql` en `src/main/resources/db/migration/`;
  `dev` usa `ddl-auto=validate` y `prod` `ddl-auto=none`. El contrato está en
  [`src/main/resources/static/api-docs/gestioneventos-v1.yaml`](src/main/resources/static/api-docs/gestioneventos-v1.yaml)
  y se sirve en `GET /api-docs/gestioneventos-v1.yaml`.

---

## 9. Enlaces

- [Enunciado de la tarea](docs/ENUNCIADO.md)
- [Informe de la entrega](docs/INFORME.md)
- [Guía de migraciones con Flyway](MIGRACIONES-FLYWAY.md)
- Rúbrica: `rubrica.md` · Criterios: `ra-ce.md`
