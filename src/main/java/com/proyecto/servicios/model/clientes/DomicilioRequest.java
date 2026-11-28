package com.proyecto.servicios.model.clientes;

import com.proyecto.servicios.validation.PatronesValidacion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DomicilioRequest {

    @NotBlank(message = "La calle es obligatoria")
    @Size(min = 3, max = 63, message = "La calle debe tener entre 3 y 63 caracteres")
    private String calle;

    @NotBlank(message = "El numero exterior es obligatorio")
    private String numeroExterior;

    private String numeroInterior;

    /**
     * En Mexico debe ser una de las colonias del codigo postal segun el
     * catalogo de Correos de Mexico (GET /catalogos/codigos-postales/{cp});
     * municipio y estado se toman de ese mismo catalogo.
     */
    @NotBlank(message = "La colonia es obligatoria")
    private String colonia;

    @NotBlank(message = "El municipio es obligatorio")
    private String municipio;

    @NotBlank(message = "El estado es obligatorio")
    private String estado;

    @NotBlank(message = "El codigo postal es obligatorio")
    @Pattern(regexp = PatronesValidacion.CODIGO_POSTAL, message = "El codigo postal debe tener de 5 a 10 digitos")
    private String codigoPostal;

    @NotBlank(message = "El pais es obligatorio")
    private String pais;
}
