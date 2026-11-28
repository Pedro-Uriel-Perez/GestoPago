package com.proyecto.servicios.model.catalogos;

import java.math.BigDecimal;

/**
 * Una opcion del catalogo de ingreso mensual (GET /catalogos/rangos-ingreso).
 * Cubre de {@code minimo} (incluido) a {@code maximo} (excluido); el ultimo
 * rango tiene {@code maximo} en null.
 */
public record RangoIngresoResponse(Integer id, String descripcion, BigDecimal minimo, BigDecimal maximo) {
}
