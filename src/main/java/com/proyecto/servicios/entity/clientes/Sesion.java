package com.proyecto.servicios.entity.clientes;

import com.proyecto.servicios.config.ZonaHoraria;
import com.proyecto.servicios.security.AesStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Sesion de un cliente en un dispositivo (WEB o MOVIL). Un cliente tiene una
 * sola sesion activa: al iniciar en otro dispositivo se cierra la anterior
 * (motivoCierre = OTRO_DISPOSITIVO). identificador es
 * el "sid" que viaja dentro del JWT: permite ubicar la sesion sin tener que
 * buscar por el token, que se guarda cifrado con AES.
 */
@Entity
@Table(name = "sesiones")
@Getter
@Setter
public class Sesion {

    public static final String DISPOSITIVO_WEB = "WEB";
    public static final String DISPOSITIVO_MOVIL = "MOVIL";

    public static final String CERRADA_POR_OTRO_DISPOSITIVO = "OTRO_DISPOSITIVO";
    public static final String CERRADA_POR_EL_CLIENTE = "CIERRE";
    public static final String CERRADA_POR_INACTIVIDAD = "INACTIVIDAD";
    public static final String CERRADA_POR_BAJA = "BAJA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "cliente_id", nullable = false)
    private Integer clienteId;

    @Column(name = "identificador", nullable = false, unique = true, length = 36)
    private String identificador;

    @Column(name = "dispositivo", nullable = false, length = 10)
    private String dispositivo;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "jwt_token", columnDefinition = "TEXT")
    private String jwtToken;

    @Column(name = "activa", nullable = false)
    private Boolean activa = true;

    @Column(name = "fecha_inicio", nullable = false, updatable = false)
    private LocalDateTime fechaInicio;

    @Column(name = "fecha_ultimo_acceso", nullable = false)
    private LocalDateTime fechaUltimoAcceso;

    @Column(name = "motivo_cierre", length = 20)
    private String motivoCierre;

    @PrePersist
    void alCrear() {
        fechaInicio = LocalDateTime.now(ZonaHoraria.MEXICO);
        fechaUltimoAcceso = fechaInicio;
    }

    public void cerrar(String motivo) {
        activa = false;
        jwtToken = null;
        motivoCierre = motivo;
    }
}
