-- Segundo factor obligatorio con una app de autenticacion (Google
-- Authenticator): secreto TOTP del cliente (cifrado con AES desde la app),
-- si ya lo conecto y el ultimo periodo de 30 s que uso, para que el mismo
-- codigo no sirva dos veces.
ALTER TABLE logins ADD COLUMN IF NOT EXISTS totp_secreto TEXT;
ALTER TABLE logins ADD COLUMN IF NOT EXISTS totp_activo BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE logins ADD COLUMN IF NOT EXISTS totp_ultimo_periodo BIGINT;

-- Una sola sesion por cliente: al iniciar sesion en otro dispositivo se
-- cierra la anterior. motivo_cierre permite decirle al dispositivo cerrado
-- por que (OTRO_DISPOSITIVO, CIERRE, INACTIVIDAD, BAJA).
ALTER TABLE sesiones ADD COLUMN IF NOT EXISTS motivo_cierre VARCHAR(20);
