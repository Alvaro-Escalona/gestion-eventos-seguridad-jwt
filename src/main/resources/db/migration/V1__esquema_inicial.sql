-- V1__esquema_inicial.sql
-- Esquema original del starter (antes del slice de seguridad).
-- Tablas: organizador, evento, participante.
-- Secuencias acorde a GenerationType.SEQUENCE del dominio (no IDENTITY).

CREATE SEQUENCE evento_seq            START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE organizador_seq       START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE sequence_participante START WITH 1 INCREMENT BY 1;

CREATE TABLE organizador (
    id BIGINT NOT NULL,
    nombre VARCHAR(255) NOT NULL,
    CONSTRAINT pk_organizador PRIMARY KEY (id),
    CONSTRAINT uk_organizador_nombre UNIQUE (nombre)
);

CREATE TABLE evento (
    id BIGINT NOT NULL,
    nombre VARCHAR(255) NOT NULL,
    descripcion VARCHAR(255) NOT NULL,
    organizador_id BIGINT,
    tipo VARCHAR(50) NOT NULL,
    fecha_inicio TIMESTAMP,
    fecha_fin TIMESTAMP,
    CONSTRAINT pk_evento PRIMARY KEY (id),
    CONSTRAINT uk_evento_nombre UNIQUE (nombre),
    CONSTRAINT fk_evento_organizador FOREIGN KEY (organizador_id) REFERENCES organizador(id)
);

CREATE TABLE participante (
    id BIGINT NOT NULL,
    nombre VARCHAR(255) NOT NULL,
    usuario VARCHAR(255) NOT NULL,
    contrasenia VARCHAR(255) NOT NULL,
    evento_id BIGINT NOT NULL,
    CONSTRAINT pk_participante PRIMARY KEY (id),
    CONSTRAINT uk_participante_usuario UNIQUE (usuario),
    CONSTRAINT fk_participante_evento FOREIGN KEY (evento_id) REFERENCES evento(id)
);
