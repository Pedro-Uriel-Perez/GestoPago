package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;
import com.proyecto.servicios.model.catalogos.VerificarCorreoRequest;
import com.proyecto.servicios.model.catalogos.VerificarValorRequest;
import com.proyecto.servicios.service.ValidacionService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Validaciones que el formulario de registro hace mientras el cliente
 * escribe: formato y que el dato no este ya registrado. Publico: se usa
 * antes de que exista la cuenta. POST y no GET para que los datos no queden
 * en la URL (ni en los logs de acceso).
 */
@RestController
@RequestMapping(value = "/validaciones", produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = MediaType.APPLICATION_JSON_VALUE)
public class ValidacionController {

    private final ValidacionService validacionService;

    public ValidacionController(ValidacionService validacionService) {
        this.validacionService = validacionService;
    }

    @PostMapping("/correo")
    public ResponseEntity<CorreoVerificadoResponse> correo(@Valid @RequestBody VerificarCorreoRequest request) {
        return ResponseEntity.ok(validacionService.verificarCorreo(request.correo()));
    }

    @PostMapping("/curp")
    public ResponseEntity<CorreoVerificadoResponse> curp(@Valid @RequestBody VerificarValorRequest request) {
        return ResponseEntity.ok(validacionService.verificarCurp(request.valor()));
    }

    @PostMapping("/rfc")
    public ResponseEntity<CorreoVerificadoResponse> rfc(@Valid @RequestBody VerificarValorRequest request) {
        return ResponseEntity.ok(validacionService.verificarRfc(request.valor()));
    }
}
