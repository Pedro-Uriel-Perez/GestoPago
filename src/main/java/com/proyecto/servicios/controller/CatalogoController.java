package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.catalogos.CodigoPostalResponse;
import com.proyecto.servicios.model.catalogos.OcupacionResponse;
import com.proyecto.servicios.model.catalogos.RangoIngresoResponse;
import com.proyecto.servicios.service.CatalogoService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Catalogos del formulario de registro. Son publicos (como /nacionalidades):
 * se usan antes de que el cliente tenga cuenta.
 */
@RestController
@RequestMapping(value = "/catalogos", produces = MediaType.APPLICATION_JSON_VALUE)
public class CatalogoController {

    private final CatalogoService catalogoService;

    public CatalogoController(CatalogoService catalogoService) {
        this.catalogoService = catalogoService;
    }

    @GetMapping("/ocupaciones")
    public ResponseEntity<List<OcupacionResponse>> ocupaciones() {
        return ResponseEntity.ok(catalogoService.obtenerOcupaciones());
    }

    @GetMapping("/rangos-ingreso")
    public ResponseEntity<List<RangoIngresoResponse>> rangosIngreso() {
        return ResponseEntity.ok(catalogoService.obtenerRangosIngreso());
    }

    /** Estado, municipio y colonias de un codigo postal (catalogo de Correos de Mexico). */
    @GetMapping("/codigos-postales/{codigoPostal}")
    public ResponseEntity<CodigoPostalResponse> codigoPostal(@PathVariable String codigoPostal) {
        return ResponseEntity.ok(catalogoService.consultarCodigoPostal(codigoPostal));
    }
}
