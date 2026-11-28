package com.proyecto.servicios.model.compras;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Un pago del historial del cliente (GET /compras y GET /compras/{id}). */
@Getter
@Setter
@NoArgsConstructor
public class PagoResponse {

    private Integer id;

    private String operacionId;

    private Integer idProducto;

    private Integer idServicio;

    private String nombreProducto;

    private String nombreServicio;

    private String logoUrl;

    private String telefono;

    private String referencia;

    private BigDecimal monto;

    /** EXITOSO, RECHAZADO o PENDIENTE. */
    private String estado;

    /** Folio de la transaccion en GestoPago (ID_TX). */
    private String idTransaccion;

    private String numeroAutorizacion;

    private String mensaje;

    private LocalDateTime fecha;

    // --- Comprobante ---

    /** Descripcion corta del pago, ej. "Recarga de $10.00 Telcel". */
    private String concepto;

    /** Codigo de respuesta de GestoPago (01 = exitoso). */
    private String codigoRespuesta;

    private String upc;

    /** Hora local enviada a GestoPago (yyyyMMddHHmmss). */
    private String horaLocal;

    private String unidad;

    /** Codigo del dispositivo (terminal) registrado en GestoPago. */
    private String dispositivo;

    private String comision;

    /** PIN de tarjetas de regalo/suscripciones, si GestoPago lo entrego. */
    private String codigoCanje;

    /** Leyenda de aclaraciones y quejas del producto. */
    private String leyenda;

    /** Solo en el detalle: numero de cuenta enmascarado (****1234). */
    private String cuenta;

    /** Solo en el detalle: nombre del titular. */
    private String cliente;
}
