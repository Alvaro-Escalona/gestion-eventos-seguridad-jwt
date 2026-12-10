# Migraciones de esquema con Flyway

Ya hay un evento guardado. **¿Cómo añadimos el aforo sin borrar el evento ni
pedir a cada equipo que ejecute el SQL a mano?** Primero lo probaremos en una
base temporal. Después verás qué debes trasladar al modelo real de Gestión de
Eventos. Es una práctica de familiarización, no una entrega evaluable.

---

## 1. Conceptos previos de SQL

Antes de escribir una migración conviene distinguir dos grandes grupos de sentencias SQL:

| Grupo | Significado | Ejemplos |
|-------|-------------|----------|
| **DDL** (Data Definition Language) | Define la estructura de la base de datos. | `CREATE TABLE`, `ALTER TABLE`, `CREATE SEQUENCE`, `CREATE INDEX` |
| **DML** (Data Manipulation Language) | Inserta, actualiza o elimina filas. | `INSERT`, `UPDATE`, `DELETE` |
| Consulta | Lee filas sin modificarlas. | `SELECT` |

Flyway versiona los **scripts que cambian la base de datos**: pueden contener
DDL y también DML, por ejemplo para rellenar el aforo de eventos existentes.
Su tabla de historial (`flyway_schema_history`) guarda qué scripts se han
aplicado, en qué orden y con qué suma de comprobación (*checksum*). Eso permite:

- Reconstruir el esquema desde cero en un entorno nuevo.
- Probar una evolución del esquema y comprobar que conserva los datos que debe conservar.
- Detectar si alguien modifica una migración ya aplicada.

**Flyway no es una herramienta de backup de filas.** Si una migración necesita datos de referencia (por ejemplo, una tabla de tipos de evento), puedes incluir `INSERT` controlados, pero las filas de usuario se crean con la API, no con las migraciones.

### Elementos del esquema que verás en este dominio

- **Tabla**: almacena filas de una entidad (`evento`, `organizador`, `participante`).
- **Columna**: cada atributo. Puede ser obligatoria (`NOT NULL`) u opcional (`NULL`).
- **Clave primaria** (`PRIMARY KEY`): identifica cada fila. En el proyecto las entidades usan `Long` con `@GeneratedValue`.
- **Clave foránea** (`FOREIGN KEY`): relaciona tablas. Ejemplo: `evento.organizador_id` referencia a `organizador.id`.
- **Restricción `UNIQUE`**: impide valores duplicados. Ejemplo: `evento.nombre` es único.
- **Secuencia / identidad**: mecanismo para generar automáticamente el valor de la clave primaria.

---

## 2. Qué ocurre hoy en este starter

### 2.1 Perfiles y `ddl-auto=create-drop`

Revisa los perfiles actuales:

- `application-dev.properties` → H2 en memoria + `spring.jpa.hibernate.ddl-auto=create-drop`.
- `application-test.properties` → H2 en memoria aislada + `create-drop`.
- `application-prod.properties` → `ddl-auto=none`, pero la URL de PostgreSQL está comentada.

`create-drop` significa que Hibernate crea las tablas al arrancar y las borra al
cerrar normalmente. Es cómodo para prototipar, pero **no es un sistema de
migraciones**. Flyway está integrado mediante `spring-boot-starter-flyway`;
como no hay scripts reales en `src/main/resources/db/migration`, no aplica ninguno.

### 2.2 Spring Boot autoconfigura Flyway

Con el *starter* en el classpath, Spring Boot:

1. Crea un bean `Flyway` a partir del `DataSource` configurado.
2. Busca migraciones en `classpath:db/migration` por defecto.
3. Ejecuta `migrate()` durante el arranque.

No necesitas la CLI de Flyway para esto. La CLI es útil para operaciones manuales en servidores, pero en un proyecto Spring Boot la autoconfiguración la invoca sola.

> **No intentes ejecutar `flyway baseline` o `flyway repair` como atajo.** `baseline` sirve para empezar a versionar un esquema preexistente y `repair` para corregir la tabla de historial en casos concretos. En este módulo no se usan como forma de evitar diseñar bien las migraciones.

---

## 3. Convenciones obligatorias

### Nombres de archivo y rutas

Las migraciones SQL de Flyway siguen este patrón:

```text
db/migration/V{version}__{descripcion}.sql
```

- `V` mayúscula seguida de un número de versión.
- **Doble guion bajo** `__` separa versión y descripción.
- La descripción puede contener palabras separadas por guiones bajos.

Ejemplos válidos:

```text
src/main/resources/db/migration/V1__Esquema_inicial.sql
src/main/resources/db/migration/V2__Anadir_aforo_evento.sql
src/main/resources/db/migration/V3__Tabla_participante.sql
```

### Tabla de historial y *checksum*

Flyway registra cada migración aplicada en `flyway_schema_history`, incluida su
suma de comprobación. Si modificas el SQL de una versión aplicada y la suma ya no
coincide, la validación falla. **Conserva el script aplicado**: si necesitas
corregir el esquema, añade una migración nueva con una versión libre posterior.

### Append-only

El historial de migraciones sigue una regla sencilla: añadir nuevas versiones,
sin borrar, renombrar ni reordenar las que ya se aplicaron.

---

## 4. Leer el modelo actual de Gestión de Eventos

Antes de escribir la `V1` real, repasa el modelo tal como está implementado en `src/main/java/daw2a/gestioneventos/dominio`.

### `Evento`

| Campo | Tipo Java | Restricciones JPA | Observaciones |
|-------|-----------|-------------------|---------------|
| `id` | `Long` | `@Id`, `@GeneratedValue(strategy = SEQUENCE)`, `@Column(nullable=false)` | Usa secuencia por defecto de Hibernate. |
| `nombre` | `String` | `@Column(nullable=false, unique=true)` | Obligatorio y único. |
| `descripcion` | `String` | `@Column(nullable=false)` | Obligatorio. |
| `organizador` | `Organizador` | `@ManyToOne`, `@JoinColumn(nullable=true, name="organizador_id")` | La FK es **opcional**. |
| `tipo` | `TipoEvento` | `@Column(nullable=false)`, `@Enumerated(STRING)` | Se almacena como texto; consulta los valores en `TipoEvento.java`. |
| `fechaInicio` | `LocalDateTime` | `@Column(nullable=true)` | Opcional. |
| `fechaFin` | `LocalDateTime` | `@Column(nullable=true)` | Opcional. |
| `participantes` | `List<Participante>` | `@OneToMany(mappedBy="evento", cascade=ALL, orphanRemoval=true)` | Relación inversa; no es columna. |

### `Organizador`

| Campo | Tipo Java | Restricciones JPA |
|-------|-----------|-------------------|
| `id` | `Long` | `@Id`, `@GeneratedValue(strategy = SEQUENCE)` |
| `nombre` | `String` | `@Column(unique=true, nullable=false)` |
| `eventos` | `List<Evento>` | `@OneToMany(mappedBy="organizador")` (inversa) |

### `Participante`

| Campo | Tipo Java | Restricciones JPA | Observaciones |
|-------|-----------|-------------------|---------------|
| `id` | `Long` | `@Id`, `@GeneratedValue(strategy = SEQUENCE)`, `@SequenceGenerator(name="sequence_participante", allocationSize=1)` | Generador explícito. |
| `nombre` | `String` | `@Column(nullable=false)` | Obligatorio. |
| `usuario` | `String` | `@Column(nullable=false, unique=true)`, `@Size(min=6,max=15)` | Único y obligatorio. |
| `contrasenia` | `String` | `@Column(nullable=false)` | Obligatorio. |
| `evento` | `Evento` | `@ManyToOne`, `@JoinColumn(nullable=false, name="evento_id")` | La FK `evento_id` es **obligatoria**. |

### Puntos clave para diseñar la `V1`

- Respeta `GenerationType.SEQUENCE`: identifica el nombre y el incremento de
  cada secuencia a partir del mapeo y del SQL observado. El `IDENTITY` del
  laboratorio no sustituye a las secuencias del modelo existente.
- Respeta la opcionalidad: `organizador_id` puede ser `NULL`; `evento_id` no.
- Respeta la unicidad: `nombre` en `evento` y `organizador`, `usuario` en `participante`.
- Define las claves foráneas con `FOREIGN KEY ... REFERENCES` e índices cuando sea necesario.
- Comprueba el tipo SQL efectivo del enum mapeado como texto y de las fechas
  `LocalDateTime` para el motor elegido. No añadas una zona horaria al modelo por
  copiar un ejemplo.

> **Este documento no incluye la `V1` resuelta.** Debes diseñarla tú, comparándola campo a campo con las anotaciones JPA anteriores.

---

## 5. Laboratorio: Flyway con API directa

El siguiente test no arranca el contexto de Spring. En su lugar usa la **API de Flyway directamente** sobre una base H2 **fichero** temporal y unas migraciones temporales en el sistema de archivos. ¿Por qué?

- Así controlamos dónde están los scripts, cuándo se ejecutan y contra qué base de datos.
- Evitamos que el autoconfigurado de Spring ejecute migraciones mientras observamos el comportamiento.
- Podemos simular un "reinicio" creando una segunda instancia de Flyway sobre el mismo fichero H2.
- No tocamos la aplicación real ni su esquema.

Copia el contenido en `src/test/java/daw2a/gestioneventos/FlywayLabTest.java`.

```java
package daw2a.gestioneventos;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FlywayLabTest {

    @TempDir
    Path tempDir;

    @Test
    void flywayMigraYProtegeHistorial() throws Exception {
        Path migrationsDir = tempDir.resolve("migrations");
        Files.createDirectories(migrationsDir);

        String v1 = """
                CREATE TABLE evento_demo (
                    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    nombre VARCHAR(120) NOT NULL
                );
                """;

        Files.writeString(migrationsDir.resolve("V1__EventoDemoInicial.sql"), v1);

        Path dbFile = tempDir.resolve("flywaylab");
        String url = "jdbc:h2:file:" + dbFile.toAbsolutePath();
        Flyway flyway = flyway(url, migrationsDir);

        var primeraMigracion = flyway.migrate();
        assertEquals(1, primeraMigracion.migrationsExecuted,
                "La primera ejecución debe aplicar solo V1");

        try (var conn = DriverManager.getConnection(url, "sa", "");
             var statement = conn.createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO evento_demo (id, nombre) VALUES (7, 'Charla de prueba')");
        }

        String v2 = "ALTER TABLE evento_demo ADD COLUMN aforo INTEGER;";
        Files.writeString(migrationsDir.resolve("V2__AddAforo.sql"), v2);

        var segundaMigracion = flyway.migrate();
        assertEquals(1, segundaMigracion.migrationsExecuted,
                "La segunda ejecución debe aplicar solo V2");

        try (var conn = DriverManager.getConnection(url, "sa", "");
             var statement = conn.createStatement();
             var rows = statement.executeQuery("SELECT id, nombre, aforo FROM evento_demo")) {
            assertTrue(rows.next());
            assertEquals(7, rows.getLong("id"));
            assertEquals("Charla de prueba", rows.getString("nombre"));
            assertNull(rows.getObject("aforo"));
            assertFalse(rows.next());
        }

        Flyway flyway2 = flyway(url, migrationsDir);

        var reinicio = flyway2.migrate();
        assertEquals(0, reinicio.migrationsExecuted,
                "Una instancia nueva no debe reaplicar migraciones ya ejecutadas");

        var info = flyway2.info();
        assertEquals(0, info.pending().length);
        assertEquals(java.util.List.of("1", "2"), Arrays.stream(info.applied())
                .map(migration -> migration.getVersion().getVersion())
                .toList());

        // Solo en este laboratorio desechable: cambiamos SQL ya aplicado.
        Files.writeString(migrationsDir.resolve("V1__EventoDemoInicial.sql"),
                v1.replace("VARCHAR(120)", "VARCHAR(160)"));
        var failure = assertThrows(FlywayValidateException.class,
                () -> flyway(url, migrationsDir).migrate());
        assertTrue(failure.getMessage().contains("checksum"), failure.getMessage());
    }

    private Flyway flyway(String url, Path migrations) {
        return Flyway.configure()
                .dataSource(url, "sa", "")
                .locations("filesystem:" + migrations.toAbsolutePath())
                .load();
    }
}
```

### Cómo ejecutar el laboratorio

Desde la carpeta que contiene `build.gradle`:

```bash
bash gradlew test --tests daw2a.gestioneventos.FlywayLabTest
```

En Windows usa `.\gradlew.bat` en lugar de `bash gradlew`.

> El proyecto ya incluye `spring-boot-starter-flyway` y H2 como dependencias, por lo que el test compila sin añadir nada más.

Lee el test por pasos: **una migración**, guardar la fila 7, **una migración**,
leer la fila 7 (ahora tiene `aforo`, todavía nulo) y, con una nueva instancia,
**cero migraciones**. `info()` lee el historial de la misma base. El último
paso provoca a propósito el error de validación en la copia temporal; el test
pasa si Flyway lo detecta. No se arranca Spring, no se necesita ninguna CLI y
no se añade ningún script al directorio real de la aplicación.

---

## 6. Checklist para diseñar tu `V1` real

Cuando decidas migrar la aplicación de `create-drop` a Flyway, sigue este orden:

1. Elige una **base vacía y desechable** y comprueba el perfil y URL JDBC.
   Prepara la V1 y el cambio a `ddl-auto=validate` juntos en esa configuración.
2. **Diseña `V1__Esquema_inicial.sql`** a partir del modelo:
   - Tablas `evento`, `organizador`, `participante`.
   - Claves primarias y secuencias compatibles con el mapeo actual.
   - Columnas `NOT NULL`/`NULL` según las anotaciones JPA.
   - Restricciones `UNIQUE` sobre `evento.nombre`, `organizador.nombre` y `participante.usuario`.
   - Clave foránea opcional `evento.organizador_id`.
   - Clave foránea obligatoria `participante.evento_id`.
   - Tipo de columna compatible con el enum mapeado como texto.
3. **Prueba la `V1` con H2**: comprueba el historial, que la aplicación arranca
   con `ddl-auto=validate` y que puede guardar y leer datos. No borres ni uses
   `clean` sobre una base existente para forzar el arranque.
4. **Añade datos mínimos si es necesario** solo como referencia, nunca como contenido de usuario.
5. **Diseña evoluciones posteriores** (`V2`, `V3`...) siempre añadiendo archivos nuevos, nunca editando los ya aplicados.
   - Si una evolución añade una columna `NOT NULL`, primero añádela como `NULL`, rellena las filas existentes (*backfill*) y después aplica la restricción.
   - Si añades una clave foránea nueva, asegúrate de que los valores existentes cumplen la restricción antes de crearla.
6. **Haz tests de *clean + upgrade***: partiendo de una base vacía, aplica `V1`, inserta datos de prueba, aplica `V2` y verifica que los datos antiguos siguen presentes y coherentes.
7. **Verifica también con PostgreSQL** en una base de prueba separada si ese es
   el motor de destino. El verde de H2 solo acredita H2.
8. **Valida el cambio de estrategia**: la aplicación debe arrancar sin crear tablas desde JPA; Flyway debe crearlas y Hibernate solo debe validar que coinciden con las entidades.

---

## 7. Errores habituales que debes evitar

- **Editar `V1` después de ejecutarla**: Flyway detectará un *checksum* distinto y no arrancará.
- **Usar `baseline` o `repair` como solución rápida**: son operaciones de emergencia, no atajos para evitar diseñar migraciones limpias.
- **Mezclar `create-drop` con migraciones reales**: Hibernate puede recrear
  tablas que Flyway acaba de migrar. Deja que Flyway cree y evolucione el
  esquema y que Hibernate lo valide.
- **Confundir validación del mapeo con pruebas de integridad**: `validate` no
  comprueba todas las restricciones. Prueba que las escrituras inválidas se rechazan.
- **Confundir motores**: comprueba los tipos, secuencias y restricciones en cada
  motor que vayas a soportar.

---

## 8. Resumen

- Flyway versiona **cambios de esquema** (DDL), no copias de seguridad de filas.
- En este starter Flyway arranca por la autoconfiguración de Spring Boot, pero
  no aplica migraciones porque no hay scripts. `create-drop` explica quién
  crea hoy las tablas, no por qué Flyway carece de migraciones.
- Los archivos se nombran `V{n}__Descripcion.sql`, se colocan en `src/main/resources/db/migration` y nunca se editan una vez aplicados.
- El laboratorio usa la API directa de Flyway, una base H2 fichero temporal y migraciones temporales para observar idempotencia, historial y rechazo por *checksum* sin modificar la aplicación.
- Diseñar la `V1` real requiere mapear campo a campo las anotaciones JPA del dominio actual y probar primero en H2 y después en PostgreSQL.
