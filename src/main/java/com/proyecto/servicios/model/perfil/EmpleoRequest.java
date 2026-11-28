package com.proyecto.servicios.model.perfil;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body de PUT /perfil/empleo. */
public record EmpleoRequest(
        @NotNull(message = "La ocupacion es obligatoria")
        Integer ocupacionId,
        @NotBlank(message = "La empresa es obligatoria")
        @Size(max = 100, message = "La empresa no puede exceder 100 caracteres")
        String empresa,
        @NotNull(message = "El rango de ingreso mensual es obligatorio")
        Integer rangoIngresoId) {
}
