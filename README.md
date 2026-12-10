# Gestión de eventos — primera toma de contacto

Este proyecto inicial permite explorar una API de eventos, organizadores y
participantes. **Esta toma de contacto no es una entrega evaluable**: no hay que
implementar todavía autenticación, roles ni CORS. Book Catalog sigue siendo la
tarea activa.

## 1. Arrancar en local

Necesitas un **JDK 25**. Comprueba `java -version` y ejecuta los comandos desde
la carpeta que contiene `build.gradle`. Usa el wrapper incluido; no necesitas
instalar Gradle ni PostgreSQL.

```bash
bash gradlew test
bash gradlew bootRun --args='--spring.profiles.active=dev --server.address=127.0.0.1'
```

En Windows, usa `.\gradlew.bat` en lugar de `bash gradlew`. En IntelliJ,
selecciona JDK 25 también como JVM de Gradle. El perfil `dev` usa H2 en memoria
y genera datos ficticios. **Ejecuta la API solo en local y no introduzcas datos
reales**: este starter aún no protege sus operaciones con autenticación.

## 2. Probar y seguir una petición

Con la aplicación en marcha, ejecuta en otra terminal:

```bash
http GET http://127.0.0.1:8080/api/v1/eventos page==0 size==2 sort==id,asc
```

En Insomnia, puedes hacer el mismo `GET` indicando `page=0`, `size=2` y
`sort=id,asc` en la pestaña de parámetros. Prueba después `page=1` y compara
`content`, `totalElements` y `totalPages`.

Sigue la petición por `EventoControlador`, `EventoServicio`, `EventoRepo` y
`EventoMapper`. Localiza una prueba existente y explica qué comportamiento
comprueba. Como exploración opcional, busca `findByNombreContainingIgnoreCase`
en `EventoRepo` y distingue una consulta disponible en el repositorio de un
filtro expuesto por HTTP. No hace falta modificar el contrato.

## 3. Qué hace Flyway en este starter

El proyecto incluye la integración de Flyway, pero **todavía no proporciona
una migración inicial del esquema**. En desarrollo y tests, Hibernate sigue
creando las tablas de demostración con `create-drop`. Que Flyway arranque no
significa que haya aplicado migraciones. No cambies a `validate` ni apuntes a
una base compartida para esta toma de contacto.

Para ver cómo evoluciona una base sin perder filas, sigue la
[guía práctica de migraciones con Flyway](MIGRACIONES-FLYWAY.md). El laboratorio
usa una base separada y no modifica el esquema de la API.
