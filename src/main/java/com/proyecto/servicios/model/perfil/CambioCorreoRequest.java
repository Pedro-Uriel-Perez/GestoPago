package com.proyecto.servicios.model.perfil;

import com.proyecto.servicios.validation.PatronesValidacion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body de PUT /perfil/correo: el correo nuevo y el codigo de la app de autenticacion. */
public record CambioCorreoRequest(
        @NotBlank(message = "El correo electronico es obligatorio")
        @Size(max = 100, message = "El correo electronico no puede exceder 100 caracteres")
        @Pattern(regexp = PatronesValidacion.CORREO,
                message = "El correo electronico debe tener un dominio completo (ej. nombre@gmail.com)")
        String correoElectronico,
        @NotBlank(message = "El codigo es obligatorio")
        @Pattern(regexp = "^\\d{6}$", message = "El codigo debe tener 6 digitos")
        String codigo) {
}
