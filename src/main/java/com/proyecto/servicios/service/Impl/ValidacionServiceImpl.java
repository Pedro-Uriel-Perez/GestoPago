package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;
import com.proyecto.servicios.repositorys.clientes.ClienteRepository;
import com.proyecto.servicios.service.ValidacionService;
import com.proyecto.servicios.service.VerificadorCorreo;
import com.proyecto.servicios.validation.PatronesValidacion;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class ValidacionServiceImpl implements ValidacionService {

    private static final CorreoVerificadoResponse DISPONIBLE = CorreoVerificadoResponse.aceptado("Disponible");

    private final ClienteRepository clienteRepository;
    private final VerificadorCorreo verificadorCorreo;

    public ValidacionServiceImpl(ClienteRepository clienteRepository, VerificadorCorreo verificadorCorreo) {
        this.clienteRepository = clienteRepository;
        this.verificadorCorreo = verificadorCorreo;
    }

    /** Primero si ya esta registrado (consulta local) y despues el dominio (DNS). */
    @Override
    public CorreoVerificadoResponse verificarCorreo(String correo) {
        String limpio = correo == null ? "" : correo.trim();
        if (clienteRepository.existsByCorreoElectronico(limpio)) {
            return CorreoVerificadoResponse.rechazado("Ese correo ya esta registrado; inicia sesion o usa otro");
        }
        return verificadorCorreo.verificar(limpio);
    }

    @Override
    public CorreoVerificadoResponse verificarCurp(String curp) {
        String limpia = curp == null ? "" : curp.trim().toUpperCase(Locale.ROOT);
        if (!limpia.matches(PatronesValidacion.CURP)) {
            return CorreoVerificadoResponse.rechazado("La CURP no tiene un formato valido");
        }
        return clienteRepository.existsByCurp(limpia)
                ? CorreoVerificadoResponse.rechazado("Esa CURP ya esta registrada")
                : DISPONIBLE;
    }

    @Override
    public CorreoVerificadoResponse verificarRfc(String rfc) {
        String limpio = rfc == null ? "" : rfc.trim().toUpperCase(Locale.ROOT);
        if (!limpio.matches(PatronesValidacion.RFC)) {
            return CorreoVerificadoResponse.rechazado("El RFC no tiene un formato valido");
        }
        return clienteRepository.existsByRfc(limpio)
                ? CorreoVerificadoResponse.rechazado("Ese RFC ya esta registrado")
                : DISPONIBLE;
    }
}
