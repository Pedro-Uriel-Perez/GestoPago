package com.proyecto.servicios.service;

import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;

/** Revisa que un correo tenga formato valido y que su dominio exista y reciba correos. */
public interface VerificadorCorreo {

    CorreoVerificadoResponse verificar(String correo);
}
