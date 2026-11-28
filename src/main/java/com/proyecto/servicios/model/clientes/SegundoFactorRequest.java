package com.proyecto.servicios.model.clientes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Body de POST /login/2fa: el token del primer paso y el codigo de la app. */
public record SegundoFactorRequest(
        @NotBlank(message = "El token temporal es obligatorio")
        String tokenTemporal,
        @NotBlank(message = "El codigo es obligatorio")
        @Pattern(regexp = "^\\d{6}$", message = "El codigo debe tener 6 digitos")
        String codigo) {
}
