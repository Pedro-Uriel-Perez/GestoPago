package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.clientes.ClienteResponse;
import com.proyecto.servicios.model.clientes.DomicilioRequest;
import com.proyecto.servicios.model.perfil.CambioCorreoRequest;
import com.proyecto.servicios.model.perfil.CambioPasswordRequest;
import com.proyecto.servicios.model.perfil.ContactoRequest;
import com.proyecto.servicios.model.perfil.EmpleoRequest;
import com.proyecto.servicios.service.PerfilService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cambios que el cliente hace a su propio perfil. El cliente se toma del JWT
 * (no de la URL), asi nadie puede editar el perfil de otro.
 */
@RestController
@RequestMapping(value = "/perfil", produces = MediaType.APPLICATION_JSON_VALUE)
public class PerfilController {

    private final PerfilService perfilService;

    public PerfilController(PerfilService perfilService) {
        this.perfilService = perfilService;
    }

    @PutMapping(value = "/domicilio", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ClienteResponse> domicilio(@Valid @RequestBody DomicilioRequest request,
                                                     Authentication authentication) {
        return ResponseEntity.ok(perfilService.actualizarDomicilio(clienteId(authentication), request));
    }

    @PutMapping(value = "/empleo", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ClienteResponse> empleo(@Valid @RequestBody EmpleoRequest request,
                                                  Authentication authentication) {
        return ResponseEntity.ok(perfilService.actualizarEmpleo(clienteId(authentication), request));
    }

    @PutMapping(value = "/contacto", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ClienteResponse> contacto(@Valid @RequestBody ContactoRequest request,
                                                    Authentication authentication) {
        return ResponseEntity.ok(perfilService.actualizarContacto(clienteId(authentication), request));
    }

    @PutMapping(value = "/correo", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ClienteResponse> correo(@Valid @RequestBody CambioCorreoRequest request,
                                                  Authentication authentication) {
        return ResponseEntity.ok(perfilService.cambiarCorreo(clienteId(authentication), request));
    }

    @PutMapping(value = "/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> password(@Valid @RequestBody CambioPasswordRequest request,
                                         Authentication authentication) {
        perfilService.cambiarPassword(clienteId(authentication), request);
        return ResponseEntity.noContent().build();
    }

    private static Integer clienteId(Authentication authentication) {
        return (Integer) authentication.getPrincipal();
    }
}
