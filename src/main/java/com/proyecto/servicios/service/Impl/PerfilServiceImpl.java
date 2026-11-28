package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.clientes.Cliente;
import com.proyecto.servicios.entity.clientes.Domicilio;
import com.proyecto.servicios.entity.clientes.Login;
import com.proyecto.servicios.exception.NegocioException;
import com.proyecto.servicios.mapper.ClienteMapper;
import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;
import com.proyecto.servicios.model.clientes.ClienteResponse;
import com.proyecto.servicios.model.clientes.DomicilioRequest;
import com.proyecto.servicios.model.perfil.CambioCorreoRequest;
import com.proyecto.servicios.model.perfil.CambioPasswordRequest;
import com.proyecto.servicios.model.perfil.ContactoRequest;
import com.proyecto.servicios.model.perfil.EmpleoRequest;
import com.proyecto.servicios.repositorys.clientes.ClienteRepository;
import com.proyecto.servicios.repositorys.clientes.DomicilioRepository;
import com.proyecto.servicios.repositorys.clientes.LoginRepository;
import com.proyecto.servicios.security.SegundoFactor;
import com.proyecto.servicios.service.CatalogoService;
import com.proyecto.servicios.service.ClienteService;
import com.proyecto.servicios.service.LoginService;
import com.proyecto.servicios.service.PerfilService;
import com.proyecto.servicios.service.ValidacionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class PerfilServiceImpl implements PerfilService {

    private final ClienteRepository clienteRepository;
    private final DomicilioRepository domicilioRepository;
    private final LoginRepository loginRepository;
    private final ClienteMapper clienteMapper;
    private final CatalogoService catalogoService;
    private final ValidacionService validacionService;
    private final SegundoFactor segundoFactor;
    private final LoginService loginService;
    private final ClienteService clienteService;

    public PerfilServiceImpl(ClienteRepository clienteRepository,
                             DomicilioRepository domicilioRepository,
                             LoginRepository loginRepository,
                             ClienteMapper clienteMapper,
                             CatalogoService catalogoService,
                             ValidacionService validacionService,
                             SegundoFactor segundoFactor,
                             LoginService loginService,
                             ClienteService clienteService) {
        this.clienteRepository = clienteRepository;
        this.domicilioRepository = domicilioRepository;
        this.loginRepository = loginRepository;
        this.clienteMapper = clienteMapper;
        this.catalogoService = catalogoService;
        this.validacionService = validacionService;
        this.segundoFactor = segundoFactor;
        this.loginService = loginService;
        this.clienteService = clienteService;
    }

    @Override
    public ClienteResponse actualizarDomicilio(Integer clienteId, DomicilioRequest datos) {
        catalogoService.validarDomicilio(datos);
        Domicilio domicilio = domicilioRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "No tienes un domicilio registrado"));
        clienteMapper.actualizarEntity(datos, domicilio);
        domicilioRepository.save(domicilio);
        log.info("Domicilio actualizado. clienteId={}", clienteId);
        return clienteService.obtenerPorId(clienteId);
    }

    @Override
    public ClienteResponse actualizarEmpleo(Integer clienteId, EmpleoRequest empleo) {
        Cliente cliente = buscarCliente(clienteId);
        cliente.setOcupacion(catalogoService.buscarOcupacion(empleo.ocupacionId()));
        cliente.setRangoIngreso(catalogoService.buscarRangoIngreso(empleo.rangoIngresoId()));
        cliente.setEmpresa(empleo.empresa().trim());
        clienteRepository.save(cliente);
        log.info("Empleo actualizado. clienteId={}", clienteId);
        return clienteService.obtenerPorId(clienteId);
    }

    @Override
    public ClienteResponse actualizarContacto(Integer clienteId, ContactoRequest contacto) {
        Cliente cliente = buscarCliente(clienteId);
        cliente.setTelefonoMovil(contacto.telefonoMovil());
        cliente.setTelefonoAlternativo(contacto.telefonoAlternativo());
        clienteRepository.save(cliente);
        log.info("Telefonos actualizados. clienteId={}", clienteId);
        return clienteService.obtenerPorId(clienteId);
    }

    /**
     * Primero se revisa el correo nuevo (formato, dominio y que no lo use
     * otro cliente) y despues el codigo: asi un correo mal escrito no gasta
     * el codigo de la app.
     */
    @Override
    @Transactional
    public ClienteResponse cambiarCorreo(Integer clienteId, CambioCorreoRequest cambio) {
        Cliente cliente = buscarCliente(clienteId);
        String nuevo = cambio.correoElectronico().trim();
        if (nuevo.equalsIgnoreCase(cliente.getCorreoElectronico())) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Ese ya es tu correo");
        }
        CorreoVerificadoResponse verificacion = validacionService.verificarCorreo(nuevo);
        if (!verificacion.valido()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, verificacion.mensaje());
        }
        segundoFactor.verificar(clienteId, cambio.codigo());

        cliente.setCorreoElectronico(nuevo);
        clienteRepository.save(cliente);
        Login login = loginRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "El cliente no tiene credenciales"));
        login.setCorreoLogin(nuevo);
        loginRepository.save(login);
        log.info("Correo cambiado. clienteId={}", clienteId);
        return clienteService.obtenerPorId(clienteId);
    }

    @Override
    public void cambiarPassword(Integer clienteId, CambioPasswordRequest cambio) {
        if (cambio.passwordNueva().equals(cambio.passwordActual())) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La contrasena nueva debe ser distinta de la actual");
        }
        segundoFactor.verificar(clienteId, cambio.codigo());
        loginService.cambiarPassword(clienteId, cambio.passwordActual(), cambio.passwordNueva());
    }

    private Cliente buscarCliente(Integer clienteId) {
        return clienteRepository.findById(clienteId)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "No existe un cliente con id " + clienteId));
    }
}
