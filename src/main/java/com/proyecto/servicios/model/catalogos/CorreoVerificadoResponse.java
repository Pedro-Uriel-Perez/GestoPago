package com.proyecto.servicios.model.catalogos;

/**
 * Resultado de revisar un correo: {@code valido} es false si el formato no
 * es correcto o si su dominio no existe / no recibe correos.
 */
public record CorreoVerificadoResponse(boolean valido, String mensaje) {

    public static CorreoVerificadoResponse aceptado(String mensaje) {
        return new CorreoVerificadoResponse(true, mensaje);
    }

    public static CorreoVerificadoResponse rechazado(String mensaje) {
        return new CorreoVerificadoResponse(false, mensaje);
    }
}
