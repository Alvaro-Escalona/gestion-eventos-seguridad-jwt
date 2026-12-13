# Parte B — Lo que queda por hacer (Flyway + OpenAPI + informe)

> **Documento de traspaso entre pareja.** Quien firma la Parte A (JWT, roles,
> CORS, protección de endpoints, DTOs y errores) ya la tiene terminada y
> verificada. Aquí está todo lo necesario para cerrar la **Parte B**.
> Cuando esté entregada, puedes borrar este fichero (`docs/PARTE-B.md`).

---

## 0. Reparto acordado

| Parte | Tareas | Estado |
|-------|--------|--------|
| **A** | 1. JWT · 2. Roles · 3. CORS · 4. Protección de endpoints · 5. DTOs y errores | ✅ Hecho y en verde |
| **B** | 6. Flyway (persistencia reproducible) · 7. Contrato OpenAPI · Informe · Declaración de IA | ⬜ Pendiente |

**Reglas de oro antes de tocar nada**

1. **No rompas los tests.** Baseline actual: **53 tests, 0 fallos**. Ejecuta
   `.\gradlew.bat test` antes de empezar y después de cada cambio.
2. **Nunca edites una migración ya aplicada** (cambia el *checksum* y Flyway
   deja de arrancar). Añade versiones nuevas.
3. **No toques la Parte A** salvo para añadir lo que la tarea 6/7 exija
   (por ejemplo `spring.flyway.enabled` en el perfil `test`).
4. Los directorios `src/main/resources/db/migration/` y
   `src/test/resources/db/migration/` ya existen (solo con un `.gitkeep`):
   mete ahí tus `V*.sql`.
5. Commits claros y separados por tarea.

---

## 1. Qué ya está hecho (Parte A) — por si necesitas contexto

### Código nuevo

| Fichero | Qué hace |
|---------|----------|
| `dominio/Usuario.java`, `dominio/Rol.java` | Cuenta con username/email únicos, hash BCrypt y rol `PARTICIPANTE` \| `ORGANIZADOR` |
| `repo/UsuarioRepo.java` | Búsquedas por username/email |
| `servicio/JwtServicio.java` | Emisión HS256 (claims `sub`, `roles`, `jti`, `iat`, `exp`), validación y **blacklist de `jti` en memoria** para el logout |
| `servicio/UsuarioDetailsService.java` | Puente entre `Usuario` y Spring Security |
| `config/JwtFiltro.java` | Valida firma/caducidad/`jti` en cada petición y construye la `Authentication` |
| `config/SecurityConfig.java` | `SecurityFilterChain` stateless, CORS, `401`/`403` con formato `ApiError` |
| `web/AuthControlador.java` | `/auth/register`, `/auth/login`, `/auth/me`, `/auth/logout` |
| `dto/*RequestDTO`, `dto/*ResponseDTO` | Ninguna entidad entra ni sale por HTTP |
| `exception/ApiExceptionHandler.java` | `400`/`401`/`403`/`409`/`404` en un único formato |
| `config/DataInitializer.java` | Siembra `organizador/organizador123` y `participante/participante123` (solo perfil `dev`) |

### Tablas nuevas que **tienes que incluir en tus migraciones**

La Parte A añadió una entidad JPA que el starter no tenía: **`usuario`**.
Si la olvidas en la `V1`, el arranque fallará con `ddl-auto=validate`.

| Entidad | Tabla | Secuencia | Restricciones |
|---------|-------|-----------|---------------|
| `Usuario` | `usuario` | `usuario_seq` | `username` UNIQUE, `email` UNIQUE, `password` NOT NULL, `rol` NOT NULL (texto) |

> El campo se llama **`password`** (no `contrasenia`) y `rol` es
> `@Enumerated(STRING)` → `VARCHAR`.

---

## 2. Tarea 6 — Persistencia reproducible con Flyway

### 2.1 Estado actual

- `spring-boot-starter-flyway` y `flyway-database-postgresql` **ya están en
  `build.gradle`**. No hay que añadir dependencias.
- **`src/main/resources/db/migration/` ya existe pero está vacío** (solo hay
  un `.gitkeep`). Flyway arranca por la autoconfiguración de Spring Boot, pero
  **no aplica ninguna migración** porque no hay scripts `V*.sql`.
- Perfiles:
  - `application-dev.properties` → H2 en memoria + `ddl-auto=create-drop`
  - `application-test.properties` → H2 en memoria + `ddl-auto=create-drop`
  - `application-prod.properties` → **`ddl-auto=none`** (ya correcto), URL de
    PostgreSQL comentada

### 2.2 Paso 1 — Diseña `V1__esquema_inicial.sql`

Ruta: `src/main/resources/db/migration/V1__esquema_inicial.sql`
(doble guion bajo `__` es obligatorio).

Tablas a crear: `evento`, `organizador`, `participante` y `usuario`.

Mapeo campo a campo (léelo junto a las anotaciones de `dominio/*.java`; la
guía `MIGRACIONES-FLYWAY.md` §4 tiene la misma tabla):

**`organizador`**

| Columna | Tipo | Restricción |
|---------|------|-------------|
| `id` | BIGINT | PK, viene de `organizador_seq` |
| `nombre` | VARCHAR | NOT NULL, UNIQUE |

**`evento`**

| Columna | Tipo | Restricción |
|---------|------|-------------|
| `id` | BIGINT | PK, viene de `evento_seq` |
| `nombre` | VARCHAR | NOT NULL, UNIQUE |
| `descripcion` | VARCHAR | NOT NULL |
| `organizador_id` | BIGINT | **NULL permitido** → FK a `organizador(id)` |
| `tipo` | VARCHAR | NOT NULL (enum `TipoEvento` como texto) |
| `fechaInicio` | TIMESTAMP | NULL permitido |
| `fechaFin` | TIMESTAMP | NULL permitido |

> `participantes` es una relación `@OneToMany(mappedBy=...)`: **no es columna**.

**`participante`**

| Columna | Tipo | Restricción |
|---------|------|-------------|
| `id` | BIGINT | PK, viene de `sequence_participante` (allocationSize 1) |
| `nombre` | VARCHAR | NOT NULL |
| `usuario` | VARCHAR | NOT NULL, UNIQUE |
| `contrasenia` | VARCHAR | NOT NULL |
| `evento_id` | BIGINT | **NOT NULL** → FK a `evento(id)` |

**`usuario`** *(nuevo, lo añade la Parte A)*

| Columna | Tipo | Restricción |
|---------|------|-------------|
| `id` | BIGINT | PK, viene de `usuario_seq` |
| `username` | VARCHAR(50) | NOT NULL, UNIQUE |
| `email` | VARCHAR(120) | NOT NULL, UNIQUE |
| `password` | VARCHAR(100) | NOT NULL (hash BCrypt) |
| `rol` | VARCHAR | NOT NULL (`PARTICIPANTE` \| `ORGANIZADOR`) |

**Secuencias** (Hibernate usa `GenerationType.SEQUENCE`; respétalo, no uses
`IDENTITY`):

```sql
CREATE SEQUENCE evento_seq            START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE organizador_seq       START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE sequence_participante START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE usuario_seq           START WITH 1 INCREMENT BY 1;
```

> **Truco para contrastar**: puedes activar temporalmente
> `logging.level.org.hibernate.tool.hbm2ddl.SchemaExport=DEBUG` en el perfil
> `dev` para ver el DDL que Hibernate habría generado y compararlo con tu SQL.
> Úsalo como referencia, no lo pegues sin revisarlo campo a campo: la tarea es
> diseñar la migración.

### 2.3 Paso 2 — Cambia `dev` a `validate`

En `application-dev.properties`:

```properties
# Antes: spring.jpa.hibernate.ddl-auto=create-drop
spring.jpa.hibernate.ddl-auto=validate
```

Flyway crea las tablas; Hibernate solo comprueba que coinciden con las
entidades. **No** mezcles `create-drop` con migraciones reales.

### 2.4 Paso 3 — Ojo con el perfil `test` (crítico, no rompas los 53 tests)

`application-test.properties` también usa `create-drop`. En cuanto existan
migraciones, Flyway las aplicará **además** de Hibernate y ambas pelearán por
el esquema.

Solución mínima (recomendada para no arriesgar la baseline) — añade a
`src/test/resources/application.properties` **o** a
`src/main/resources/application-test.properties`:

```properties
spring.flyway.enabled=false
```

> ⚠️ `src/test/resources/application.properties` **sustituye** al de
> `src/main/resources` durante las pruebas (los recursos de test van primero
> en el classpath). Si necesitas repetir ahí una propiedad nueva, repítela.

**Ampliación opcional (buena evidencia para el informe):** en vez de
deshabilitar Flyway en `test`, déjalo activo con `ddl-auto=validate` y
comprueba que las 53 pruebas siguen en verde. Así demuestras que la `V1`
cuadra con las entidades también en el perfil de pruebas.

### 2.5 Paso 4 — `V2__...` : la migración propia del slice

Crea una **versión nueva** en `src/main/resources/db/migration/`, por ejemplo
`V2__slice_seguridad_usuario.sql`.

Dos opciones válidas, elige una y justifícala en el informe:

- **Opción recomendada:** `V1` = esquema original del starter
  (`evento`/`organizador`/`participante`) y `V2` = el **slice de seguridad**
  (`usuario` + secuencia + restricciones). Es literalmente "la migración
  propia del slice" y te deja demostrar evolución V1 → V2.
- **Alternativa:** `V1` = esquema completo (incluido `usuario`) y `V2` = un
  cambio de dominio añadido por el grupo (por ejemplo `aforo` en `evento`).

Sea cual sea: **no reordenes ni renombreses** `V1` una vez aplicada.

### 2.6 Paso 5 — Verificación obligatoria

1. **Desde cero**: base H2 fichero borrada → arranca la app → Flyway aplica
   `V1` y `V2` → `flyway_schema_history` tiene 2 filas → Hibernate `validate`
   no falla → puedes hacer `login` y `POST /api/v1/eventos`.
2. **Clean + upgrade con datos**: aplica `V1`, inserta un evento, aplica `V2`,
   comprueba que el evento sigue ahí. (Principio del laboratorio de
   `MIGRACIONES-FLYWAY.md` §5 y §6.6.)
3. **Idempotencia**: segundo arranque → `migrationsExecuted = 0`.
4. **PostgreSQL**: si es el motor de destino, repite la prueba en una base de
   separada. El verde de H2 solo acredita H2.
5. **Producción**: confirma que `application-prod.properties` sigue con
   `spring.jpa.hibernate.ddl-auto=none` (o `validate`) y `spring.sql.init.mode=never`.
   El enunciado prohíbe crear o actualizar el esquema con Hibernate en prod.

Opcional y muy demostrable: copia el `FlywayLabTest` de
`MIGRACIONES-FLYWAY.md` §5 a `src/test/java/daw2a/gestioneventos/FlywayLabTest.java`
(la guía dice que compila sin añadir dependencias).

---

## 3. Tarea 7 — Contrato OpenAPI

### 3.1 Estado actual

El esqueleto **ya existe** y está versionado en el repo:

`src/main/resources/static/api-docs/gestioneventos-v1.yaml`

```yaml
openapi: 3.1.0
info:
  title: API de gestion de eventos
  version: v1
  description: Completa este contrato antes de implementar o modificar cada slice.
paths: {}
components:
  securitySchemes:
    bearerAuth:
      type: http
      scheme: bearer
      bearerFormat: JWT
```

Está servido en `GET /api-docs/gestioneventos-v1.yaml` y esa ruta ya está
declarada como **pública** en `SecurityConfig.RUTAS_PUBLICAS`. Rellena el
contrato; **no lo sustituyas por capturas de Swagger UI** (el enunciado lo
prohíbe explícitamente).

### 3.2 Operaciones que hay que declarar

| Método | Ruta | Acceso | Notas |
|--------|------|--------|-------|
| `POST` | `/auth/register` | público | `201`, `400`, `409` |
| `POST` | `/auth/login` | público | `200`, `400`, `401` |
| `GET` | `/auth/me` | autenticado | `200`, `401` |
| `POST` | `/auth/logout` | autenticado | `200`, `401` |
| `GET` | `/api/v1/eventos` | autenticado | paginado (`page`, `size`, `sort`) → `200`, `401` |
| `GET` | `/api/v1/eventos/id/{id}` | autenticado | `200`, `401`, `404` |
| `GET` | `/api/v1/eventos/nombre/{nombre}` | autenticado | `200`, `401`, `404` |
| `POST` | `/api/v1/eventos` | **ORGANIZADOR** | `201`, `400`, `401`, `403` |
| `PUT` | `/api/v1/eventos/{id}` | **ORGANIZADOR** | `200`, `401`, `403`, `404` |
| `PUT` | `/api/v1/eventos/agregar-participante/{idEvento}/{idParticipante}` | **ORGANIZADOR** | `401`, `403` |
| `DELETE` | `/api/v1/eventos/{id}` | **ORGANIZADOR** | `204`, `401`, `403`, `404` |
| `GET` | `/api/v1/organizadores` | autenticado | `200`, `401` |
| `POST` | `/api/v1/organizadores` | **ORGANIZADOR** | `201`, `400`, `401`, `403` |
| `GET` | `/api/v1/participantes` | autenticado | `200`, `401` |
| `POST` | `/api/v1/participantes` | **ORGANIZADOR** | `201`, `400`, `401`, `403` |

> Comprueba los códigos exactos leyendo los controladores de `web/`. Las
> respuestas de error de seguridad (`401`/`403`) usan el cuerpo `ApiError`
> común: `timestamp`, `status`, `error`, `message`, `path`.
>
> ⚠️ `PUT /api/v1/eventos/agregar-participante/{id}/{id}` apunta a
> `EventoServicio.agregarParticipante`, que **todavía devuelve `null`** (TODO
> heredado del starter, fuera del alcance de la Parte A). Documenta esa
> operación con lo que devuelva hoy o déjala marcada como pendiente en el
> contrato; no la inventes.

### 3.3 Qué debe incluir el YAML

- **`security: - bearerAuth: []`** a nivel global y/o por operación; los
  endpoints `login` y `register` con `security: []` (públicos).
- **`components.schemas`**: `RegisterRequest`, `LoginRequest`, `AuthResponse`,
  `UsuarioResponse`, `EventoRequest`, `EventoResponse`, `OrganizadorRequest`,
  `ParticipanteRequest`, `ApiError`, etc. Sin incluir nunca la contraseña en
  las respuestas.
- **`components.responses`** reutilizables: `Unauthorized` (401),
  `Forbidden` (403), `BadRequest` (400), `NotFound` (404), `Conflict` (409).
- Campos `required`, enums (`TipoEvento`, `Rol`) y formatos (`date-time`).

### 3.4 Pruebas MockMvc de conformidad

Crea, por ejemplo,
`src/test/java/daw2a/gestioneventos/web/ContratoOpenApiTest.java`.

**Buenas noticias: `snakeyaml` ya está en el classpath de pruebas**
(`org.yaml:snakeyaml:2.5`, transitivo vía `spring-boot-starter`), así que
puedes parsear el contrato **sin añadir ninguna dependencia**:

```java
import org.yaml.snakeyaml.Yaml;
import java.io.InputStream;
import java.util.Map;

Map<String, Object> contrato = new Yaml().load(
        getClass().getResourceAsStream("/static/api-docs/gestioneventos-v1.yaml"));
```

La prueba debe contrastar **al menos**:

1. **Flujo correcto**: `POST /auth/login` con credenciales válidas → `200`, y
   que la operación exista en `paths` del YAML con su `security`.
2. **Un error del slice**: por ejemplo `GET /api/v1/eventos` sin token → `401`
   con cuerpo `ApiError`, y que el YAML declare esa respuesta `401`.

Ideas extra (suben la nota): comprobar que cada `path`/método del contrato
existe de verdad en la API (y viceversa), y que los `403` documentados
coinciden con las rutas `ORGANIZADOR`.

---

## 4. Informe breve (PDF o Markdown)

`tarea.md` lo pide así: *"Informe breve con las decisiones de diseño, los
endpoints implementados y la evidencia de las pruebas ejecutadas."*

Sugerencia de estructura (`docs/INFORME.md`):

1. **Decisiones de seguridad (Parte A)** — por qué stateless, por qué
   `register` otorga siempre `PARTICIPANTE`, blacklist en memoria vs. persistente,
   por qué `JwtFiltro` se declara como `@Bean` y no `@Component`, formato único
   de error `401`/`403`.
2. **Endpoints implementados** — la tabla de la §3.2, con métodos, rutas y roles.
3. **Persistencia (Parte B)** — decisión `V1`/`V2`, de `create-drop` a
   `validate`, qué se comprueba en cada perfil.
4. **Contrato OpenAPI** — decisiones de modelado y de `security`.
5. **Evidencia de las pruebas** — captura de `build/reports/tests/test/index.html`
   o salida de `.\gradlew.bat test`: **53 tests, 0 fallos**, desglose por clase.
   Añade las capturas/curl de login, `me`, CRUD con token de `ORGANIZADOR` y el
   `403` de un `PARTICIPANTE` (lo pide `01-SeguridadJWT.md`, sección *Entrega*).

---

## 5. Declaración de uso de IA

- **Obligatoria** (10 % de la nota en la rúbrica; usar IA sin declararla es
  falta de honestidad académica).
- Plantilla en `00-recursos-comunes/plantillas/` → **no viene en la descarga
  del ZIP**, hay que bajársela del aula virtual.
- Debe ser **detallada y verificable**: qué herramienta, para qué concreto
  (p. ej. "localizar el error de compilación `cannot find symbol
  SecurityFilterChain`"), y qué se revisó/entendió después. Nada de
  "usé IA para todo".

---

## 6. Checklist final de entrega

- [ ] `V1__esquema_inicial.sql` y `V2__<slice>.sql` en `src/main/resources/db/migration`
- [ ] `dev` con `ddl-auto=validate`, `prod` sin `ddl-auto` que cree/actualice esquema
- [ ] El perfil `test` no pelea con Flyway → **53 tests, 0 fallos**
- [ ] Arranque desde cero con Flyway + `validate` OK y segundo arranque sin migraciones nuevas
- [ ] `gestioneventos-v1.yaml` completo: paths, schemas, `bearerAuth`, respuestas de error
- [ ] Prueba MockMvc de conformidad (flujo OK + un error) en verde
- [ ] `docs/INFORME.md` con decisiones, endpoints y evidencia de pruebas
- [ ] Declaración de IA cumplimentada con la plantilla
- [ ] `tarea.md` **no** se sube (está en `.gitignore`) ✅
- [ ] Enlace al repo: `https://github.com/Alvaro-Escalona/gestion-eventos-seguridad-jwt` (privado: dar acceso al profesor si hace falta)

---

## 7. Comandos útiles

```bash
# Baseline: 53 tests, 0 fallos
.\gradlew.bat test

# Arrancar en local (perfil dev, H2 en memoria)
.\gradlew.bat bootRun --args='--spring.profiles.active=dev'

# Arrancar con PostgreSQL (tras configurar application-prod.properties)
.\gradlew.bat bootRun --args='--spring.profiles.active=prod'

# Ver el informe HTML de pruebas
build\reports\tests\test\index.html

# Commits y push
git add -A && git commit -m "feat(flyway): V1 esquema inicial + V2 slice"
git push
```

En Linux/macOS usa `bash gradlew` en lugar de `.\gradlew.bat`.
JAVA_HOME debe apuntar a un **JDK 25**.

---

## 8. Dónde mirar

| Qué | Dónde |
|-----|-------|
| Enunciado completo de la tarea | `docs/ENUNCIADO.md` |
| Requisitos mínimos JWT y entrega | `01-SeguridadJWT.md` |
| Rúbrica (incluye criterio de Declaración IA) | `rubrica.md` |
| RA/CE y peso del 25 % | `ra-ce.md` |
| Guía paso a paso de Flyway + laboratorio | `MIGRACIONES-FLYWAY.md` |
| Contrato por rellenar | `src/main/resources/static/api-docs/gestioneventos-v1.yaml` |
| Configuración JWT/CORS | `src/main/resources/application.properties` |
| Cadena de seguridad y rutas públicas | `src/main/java/daw2a/gestioneventos/config/SecurityConfig.java` |
