package com.proyecto.servicios.model.compras;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CompraResultadoResponse {

    private String numeroAutorizacion;

    private String idTransaccion;

    private String saldoRestante;

    private String mensaje;

    /** Id del pago en el historial (GET /compras/{id}). */
    private Integer pagoId;

    /** EXITOSO, RECHAZADO o PENDIENTE (este ultimo se responde con HTTP 202). */
    private String estado;

    /** Comprobante del pago, el mismo que se envia por correo. */
    private PagoResponse comprobante;
}
