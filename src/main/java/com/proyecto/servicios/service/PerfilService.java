package com.proyecto.servicios.service;

import com.proyecto.servicios.model.clientes.ClienteResponse;
import com.proyecto.servicios.model.clientes.DomicilioRequest;
import com.proyecto.servicios.model.perfil.CambioCorreoRequest;
import com.proyecto.servicios.model.perfil.CambioPasswordRequest;
import com.proyecto.servicios.model.perfil.ContactoRequest;
import com.proyecto.servicios.model.perfil.EmpleoRequest;

/**
 * Lo que el cliente puede cambiar de su perfil. Nombre, fecha de nacimiento,
 * CURP, RFC, sexo y nacionalidad no: son sus datos de identidad.
 */
public interface PerfilService {

    ClienteResponse actualizarDomicilio(Integer clienteId, DomicilioRequest domicilio);

    ClienteResponse actualizarEmpleo(Integer clienteId, EmpleoRequest empleo);

    ClienteResponse actualizarContacto(Integer clienteId, ContactoRequest contacto);

    /** Pide el codigo de la app de autenticacion. */
    ClienteResponse cambiarCorreo(Integer clienteId, CambioCorreoRequest cambio);

    /** Pide la contrasena actual y el codigo de la app de autenticacion. */
    void cambiarPassword(Integer clienteId, CambioPasswordRequest cambio);
}
