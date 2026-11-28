-- Catalogos del registro de clientes: la ocupacion se elige de una lista de
-- profesiones y el ingreso mensual de una lista de rangos, en lugar de
-- escribirse como texto/numero libre. clientes pasa a referenciarlos por FK
-- (mismo patron que nacionalidades en V10).
CREATE TABLE IF NOT EXISTS ocupaciones (
    id     SERIAL PRIMARY KEY,
    nombre TEXT NOT NULL UNIQUE
);

-- Se insertan en el orden en que se muestran (alfabetico, "Otra" al final).
INSERT INTO ocupaciones (nombre) VALUES
    ('Abogado(a)'),
    ('Administrador(a)'),
    ('Agricultor(a)'),
    ('Albañil'),
    ('Ama(o) de casa'),
    ('Arquitecto(a)'),
    ('Artista'),
    ('Carpintero(a)'),
    ('Chef / Cocinero(a)'),
    ('Chofer / Conductor(a)'),
    ('Comerciante'),
    ('Consultor(a)'),
    ('Contador(a)'),
    ('Dentista'),
    ('Desempleado(a)'),
    ('Diseñador(a)'),
    ('Economista'),
    ('Electricista'),
    ('Empleado(a) de gobierno'),
    ('Empleado(a) del sector privado'),
    ('Empresario(a)'),
    ('Enfermero(a)'),
    ('Estilista'),
    ('Estudiante'),
    ('Farmacéutico(a)'),
    ('Fotógrafo(a)'),
    ('Ingeniero(a)'),
    ('Jubilado(a) / Pensionado(a)'),
    ('Mecánico(a)'),
    ('Médico(a)'),
    ('Mesero(a)'),
    ('Militar'),
    ('Músico(a)'),
    ('Nutriólogo(a)'),
    ('Obrero(a)'),
    ('Panadero(a)'),
    ('Periodista'),
    ('Piloto'),
    ('Plomero(a)'),
    ('Policía'),
    ('Profesor(a) / Docente'),
    ('Programador(a) / Desarrollador(a)'),
    ('Psicólogo(a)'),
    ('Químico(a)'),
    ('Recepcionista'),
    ('Secretario(a)'),
    ('Técnico(a)'),
    ('Trabajador(a) independiente'),
    ('Vendedor(a)'),
    ('Veterinario(a)'),
    ('Otra')
ON CONFLICT (nombre) DO NOTHING;

-- Rangos de $5,000: [minimo, maximo). El ultimo no tiene tope.
CREATE TABLE IF NOT EXISTS rangos_ingreso (
    id          SERIAL PRIMARY KEY,
    descripcion TEXT          NOT NULL UNIQUE,
    minimo      NUMERIC(12,2) NOT NULL,
    maximo      NUMERIC(12,2)
);

INSERT INTO rangos_ingreso (descripcion, minimo, maximo) VALUES
    ('Menos de $10,000',      0,     10000),
    ('$10,000 a $15,000', 10000,     15000),
    ('$15,000 a $20,000', 15000,     20000),
    ('$20,000 a $25,000', 20000,     25000),
    ('$25,000 a $30,000', 25000,     30000),
    ('$30,000 a $35,000', 30000,     35000),
    ('$35,000 a $40,000', 35000,     40000),
    ('$40,000 a $45,000', 40000,     45000),
    ('$45,000 a $50,000', 45000,     50000),
    ('Más de $50,000',    50000,     NULL)
ON CONFLICT (descripcion) DO NOTHING;

ALTER TABLE clientes ADD COLUMN IF NOT EXISTS ocupacion_id INTEGER;
ALTER TABLE clientes ADD COLUMN IF NOT EXISTS rango_ingreso_id INTEGER;

-- Clientes ya registrados: la ocupacion escrita se busca al inicio del
-- nombre del catalogo ("Ingeniero" -> "Ingeniero(a)"); lo que no coincide
-- cae en "Otra". El ingreso se pasa al rango que lo contiene.
UPDATE clientes c
SET ocupacion_id = o.id
FROM ocupaciones o
WHERE c.ocupacion_id IS NULL
  AND trim(c.ocupacion) <> ''
  AND starts_with(lower(o.nombre), lower(trim(c.ocupacion)));

UPDATE clientes
SET ocupacion_id = (SELECT id FROM ocupaciones WHERE nombre = 'Otra')
WHERE ocupacion_id IS NULL;

UPDATE clientes c
SET rango_ingreso_id = r.id
FROM rangos_ingreso r
WHERE c.rango_ingreso_id IS NULL
  AND c.ingreso_mensual >= r.minimo
  AND (r.maximo IS NULL OR c.ingreso_mensual < r.maximo);

ALTER TABLE clientes
    ALTER COLUMN ocupacion_id SET NOT NULL,
    ALTER COLUMN rango_ingreso_id SET NOT NULL,
    ADD CONSTRAINT fk_clientes_ocupacion FOREIGN KEY (ocupacion_id) REFERENCES ocupaciones (id),
    ADD CONSTRAINT fk_clientes_rango_ingreso FOREIGN KEY (rango_ingreso_id) REFERENCES rangos_ingreso (id),
    DROP CONSTRAINT IF EXISTS ck_clientes_ingreso_mensual_positivo,
    DROP COLUMN ocupacion,
    DROP COLUMN ingreso_mensual;
