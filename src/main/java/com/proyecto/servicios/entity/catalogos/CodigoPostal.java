package com.proyecto.servicios.entity.catalogos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Un asentamiento (colonia, fraccionamiento, ejido...) del catalogo de
 * codigos postales de Correos de Mexico (V17). Un codigo postal tiene uno o
 * varios asentamientos, todos del mismo municipio y estado.
 */
@Entity
@Table(name = "codigos_postales")
@Getter
@Setter
public class CodigoPostal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "codigo_postal", nullable = false, length = 10)
    private String codigoPostal;

    @Column(name = "asentamiento", nullable = false, columnDefinition = "TEXT")
    private String asentamiento;

    @Column(name = "tipo_asentamiento", columnDefinition = "TEXT")
    private String tipoAsentamiento;

    @Column(name = "municipio", nullable = false, columnDefinition = "TEXT")
    private String municipio;

    @Column(name = "estado", nullable = false, columnDefinition = "TEXT")
    private String estado;

    @Column(name = "ciudad", columnDefinition = "TEXT")
    private String ciudad;
}
