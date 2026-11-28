package com.proyecto.servicios.model.perfil;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body de PUT /perfil/password. */
public record CambioPasswordRequest(
        @NotBlank(message = "La contrasena actual es obligatoria")
        String passwordActual,
        @NotBlank(message = "La contrasena nueva es obligatoria")
        @Size(min = 8, max = 100, message = "La contrasena nueva debe tener al menos 8 caracteres")
        String passwordNueva,
        @NotBlank(message = "El codigo es obligatorio")
        @Pattern(regexp = "^\\d{6}$", message = "El codigo debe tener 6 digitos")
        String codigo) {
}
