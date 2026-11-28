package com.proyecto.servicios.model.catalogos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body de POST /validaciones/curp y /validaciones/rfc. */
public record VerificarValorRequest(
        @NotBlank(message = "El valor es obligatorio")
        @Size(max = 18, message = "El valor no puede exceder 18 caracteres")
        String valor) {
}
