-- V2__slice_seguridad_usuario.sql
-- Migracion propia del slice de seguridad (Parte A).
-- Anade la tabla usuario con sus secuencias y restricciones.

CREATE SEQUENCE usuario_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE usuario (
    id BIGINT NOT NULL,
    username VARCHAR(50) NOT NULL,
    email VARCHAR(120) NOT NULL,
    password VARCHAR(100) NOT NULL,
    rol VARCHAR(255) NOT NULL,
    CONSTRAINT pk_usuario PRIMARY KEY (id),
    CONSTRAINT uk_usuario_username UNIQUE (username),
    CONSTRAINT uk_usuario_email UNIQUE (email)
);
