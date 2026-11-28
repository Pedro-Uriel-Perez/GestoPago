package com.proyecto.servicios.entity.catalogos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Catalogo de ocupaciones/profesiones del registro de clientes (V16). */
@Entity
@Table(name = "ocupaciones")
@Getter
@Setter
public class Ocupacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "nombre", nullable = false, unique = true, columnDefinition = "TEXT")
    private String nombre;
}
