package com.proyecto.servicios.model.catalogos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body de POST /validaciones/correo. */
public record VerificarCorreoRequest(
        @NotBlank(message = "El correo electronico es obligatorio")
        @Size(max = 100, message = "El correo electronico no puede exceder 100 caracteres")
        String correo) {
}
