-- Datos del comprobante (ticket) de cada pago, exitoso o rechazado: lo que
-- se mando a GestoPago (upc, hora local, unidad, dispositivo) y lo que
-- respondio (comision, codigo de canje), mas la leyenda de aclaraciones del
-- producto copiada del catalogo al momento del pago.
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS upc VARCHAR(40);
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS hora_local VARCHAR(14);
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS unidad TEXT;
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS dispositivo TEXT;
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS comision TEXT;
-- Cifrado con AesStringConverter: es el codigo que el cliente canjea
-- (tarjetas de regalo, suscripciones), vale dinero.
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS codigo_canje TEXT;
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS leyenda TEXT;
