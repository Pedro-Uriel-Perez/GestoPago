-- Catalogo nacional de codigos postales de Correos de Mexico (SEPOMEX): una
-- fila por asentamiento (colonia, fraccionamiento, ejido...). La tabla se
-- crea vacia: la licencia del archivo de SEPOMEX permite el uso particular
-- pero no su distribucion, asi que no se incluye en el repositorio; la app
-- lo descarga directo de Correos de Mexico al arrancar
-- (CodigosPostalesArranque) y lo carga aqui.
CREATE TABLE IF NOT EXISTS codigos_postales (
    id                SERIAL PRIMARY KEY,
    codigo_postal     VARCHAR(10) NOT NULL,
    asentamiento      TEXT        NOT NULL,
    tipo_asentamiento TEXT,
    municipio         TEXT        NOT NULL,
    estado            TEXT        NOT NULL,
    ciudad            TEXT
);

CREATE INDEX IF NOT EXISTS ix_codigos_postales_cp ON codigos_postales (codigo_postal);
