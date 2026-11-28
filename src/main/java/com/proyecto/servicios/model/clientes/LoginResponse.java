package com.proyecto.servicios.model.clientes;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Respuesta de POST /login y POST /login/2fa. El inicio de sesion va en dos
 * pasos: la contrasena correcta no da el JWT todavia, sino un tokenTemporal
 * (5 minutos) para mandar el codigo de la app de autenticacion.
 *
 * paso:
 * - CODIGO_2FA: el cliente ya conecto su app; falta el codigo de 6 digitos.
 * - CONFIGURAR_2FA: aun no la conecta; se manda el QR (y el secreto para
 *   escribirlo a mano) y se confirma con el primer codigo.
 * - LISTO: trae el jwt de la sesion.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoginResponse {

    public static final String PASO_CODIGO = "CODIGO_2FA";
    public static final String PASO_CONFIGURAR = "CONFIGURAR_2FA";
    public static final String PASO_LISTO = "LISTO";

    private String paso;
    private String jwt;
    private String tokenTemporal;
    /** Clave en Base32 para agregarla a mano en la app. */
    private String secreto;
    /** otpauth://totp/... (lo que lleva el QR; en el celular abre la app directo). */
    private String uriOtpauth;
    /** Codigo QR en PNG como data URI. */
    private String qr;

    public LoginResponse(String jwt) {
        this.paso = PASO_LISTO;
        this.jwt = jwt;
    }

    public static LoginResponse pedirCodigo(String tokenTemporal) {
        LoginResponse r = new LoginResponse();
        r.paso = PASO_CODIGO;
        r.tokenTemporal = tokenTemporal;
        return r;
    }

    public static LoginResponse configurar(String tokenTemporal, String secreto, String uriOtpauth, String qr) {
        LoginResponse r = new LoginResponse();
        r.paso = PASO_CONFIGURAR;
        r.tokenTemporal = tokenTemporal;
        r.secreto = secreto;
        r.uriOtpauth = uriOtpauth;
        r.qr = qr;
        return r;
    }
}
