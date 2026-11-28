package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;
import com.proyecto.servicios.model.catalogos.VerificarCorreoRequest;
import com.proyecto.servicios.service.VerificadorCorreo;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Validaciones que el formulario de registro hace mientras el cliente
 * escribe. Publico: se usa antes de que exista la cuenta. POST y no GET para
 * que el correo no quede en la URL (ni en los logs de acceso).
 */
@RestController
@RequestMapping(value = "/validaciones", produces = MediaType.APPLICATION_JSON_VALUE)
public class ValidacionController {

    private final VerificadorCorreo verificadorCorreo;

    public ValidacionController(VerificadorCorreo verificadorCorreo) {
        this.verificadorCorreo = verificadorCorreo;
    }

    @PostMapping(value = "/correo", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CorreoVerificadoResponse> correo(@Valid @RequestBody VerificarCorreoRequest request) {
        return ResponseEntity.ok(verificadorCorreo.verificar(request.correo()));
    }
}
