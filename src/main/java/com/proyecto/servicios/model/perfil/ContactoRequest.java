package com.proyecto.servicios.model.perfil;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Body de PUT /perfil/contacto. */
public record ContactoRequest(
        @NotBlank(message = "El telefono movil es obligatorio")
        @Pattern(regexp = "^\\d{10}$", message = "El telefono movil debe contener exactamente 10 digitos")
        String telefonoMovil,
        @Pattern(regexp = "^\\d{10}$", message = "El telefono alternativo debe contener exactamente 10 digitos")
        String telefonoAlternativo) {
}
