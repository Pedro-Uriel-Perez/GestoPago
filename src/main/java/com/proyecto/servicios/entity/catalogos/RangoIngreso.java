package com.proyecto.servicios.entity.catalogos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Rango de ingreso mensual que el cliente elige al registrarse (V16):
 * cubre de {@code minimo} (incluido) a {@code maximo} (excluido); el ultimo
 * rango no tiene maximo.
 */
@Entity
@Table(name = "rangos_ingreso")
@Getter
@Setter
public class RangoIngreso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "descripcion", nullable = false, unique = true, columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "minimo", nullable = false, precision = 12, scale = 2)
    private BigDecimal minimo;

    @Column(name = "maximo", precision = 12, scale = 2)
    private BigDecimal maximo;
}
