package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.clientes.Cliente;
import com.proyecto.servicios.model.clientes.LoginResponse;
import com.proyecto.servicios.model.clientes.SesionResponse;

import java.util.List;

public interface LoginService {

    /**
     * Crea el registro de seguridad/login del cliente al momento del
     * registro, guardando el hash (BCrypt) de su contrasena. Se separa de
     * iniciarSesion porque debe existir desde el registro, no hasta el
     * primer login.
     */
    void registrarCredenciales(Cliente cliente, String passwordPlano);

    /**
     * Primer paso: verifica correo + contrasena. No abre la sesion todavia:
     * regresa un token temporal para el codigo de la app de autenticacion
     * (y el QR para conectarla, si aun no lo hace).
     */
    LoginResponse iniciarSesion(String correoElectronico, String passwordPlano, String dispositivo);

    /**
     * Segundo paso: con el codigo correcto abre la sesion en el dispositivo
     * del primer paso y emite el JWT. Solo hay una sesion por cliente: la
     * que tuviera abierta en otro dispositivo se cierra y se le avisa por
     * correo.
     */
    LoginResponse completarInicioSesion(String tokenTemporal, String codigo);

    /** Cambia la contrasena si la actual es correcta (401 si no). */
    void cambiarPassword(Integer clienteId, String passwordActual, String passwordNueva);

    /** Cierra la sesion indicada (la del dispositivo que lo pide). */
    void cerrarSesion(Integer clienteId, String sesionId);

    /**
     * Cierra todas las sesiones del cliente (web y movil), por ejemplo al
     * darlo de baja.
     */
    void cerrarTodasLasSesiones(Integer clienteId);

    /**
     * Sesiones activas del cliente, marcando cual es la que hace la consulta.
     */
    List<SesionResponse> obtenerSesionesActivas(Integer clienteId, String sesionActualId);

    /**
     * Cierra las sesiones cuyo ultimo acceso supera el umbral de inactividad
     * configurado. Corre en una tarea programada.
     */
    void cerrarSesionesInactivas();
}
