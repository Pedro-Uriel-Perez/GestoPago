package com.proyecto.servicios.service;

import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;

/**
 * Revisiones que el formulario de registro hace mientras el cliente escribe:
 * formato y que el dato no este ya registrado por otro cliente.
 */
public interface ValidacionService {

    CorreoVerificadoResponse verificarCorreo(String correo);

    CorreoVerificadoResponse verificarCurp(String curp);

    CorreoVerificadoResponse verificarRfc(String rfc);
}
