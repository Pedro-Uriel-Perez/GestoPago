package com.proyecto.servicios.model.catalogos;

import java.util.List;

/**
 * Lo que el catalogo de Correos de Mexico dice de un codigo postal
 * (GET /catalogos/codigos-postales/{cp}): su estado y municipio, y las
 * colonias entre las que el cliente elige la suya.
 */
public record CodigoPostalResponse(String codigoPostal, String estado, String municipio, String ciudad,
                                   List<ColoniaResponse> colonias) {
}
