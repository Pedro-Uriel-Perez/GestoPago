package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.config.ZonaHoraria;
import com.proyecto.servicios.entity.clientes.Cliente;
import com.proyecto.servicios.entity.clientes.Login;
import com.proyecto.servicios.entity.clientes.Sesion;
import com.proyecto.servicios.exception.NegocioException;
import com.proyecto.servicios.model.clientes.LoginResponse;
import com.proyecto.servicios.model.clientes.SesionResponse;
import com.proyecto.servicios.repositorys.clientes.ClienteRepository;
import com.proyecto.servicios.repositorys.clientes.LoginRepository;
import com.proyecto.servicios.repositorys.clientes.SesionRepository;
import com.proyecto.servicios.security.CodigoQr;
import com.proyecto.servicios.security.JwtService;
import com.proyecto.servicios.security.SegundoFactor;
import com.proyecto.servicios.security.Totp;
import com.proyecto.servicios.service.LoginService;
import com.proyecto.servicios.service.MailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class LoginServiceImpl implements LoginService {

    // Mismo mensaje para correo inexistente, contrasena incorrecta o cliente
    // dado de baja, para no revelar cual de los tres fallo.
    private static final String MENSAJE_CREDENCIALES_INVALIDAS = "Correo o contrasena incorrectos";

    private static final Duration VIGENCIA_PRIMER_PASO = Duration.ofMinutes(5);
    private static final String PREFIJO_PRIMER_PASO = "login:2fa:";
    private static final String SEPARADOR = "|";

    private final ClienteRepository clienteRepository;
    private final LoginRepository loginRepository;
    private final SesionRepository sesionRepository;
    private final JwtService jwtService;
    private final MailService mailService;
    private final Totp totp;
    private final SegundoFactor segundoFactor;
    private final StringRedisTemplate redisTemplate;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Value("${security.session.inactividad-minutos}")
    private long inactividadMinutos;

    public LoginServiceImpl(ClienteRepository clienteRepository,
                             LoginRepository loginRepository,
                             SesionRepository sesionRepository,
                             JwtService jwtService,
                             MailService mailService,
                             Totp totp,
                             SegundoFactor segundoFactor,
                             StringRedisTemplate redisTemplate) {
        this.clienteRepository = clienteRepository;
        this.loginRepository = loginRepository;
        this.sesionRepository = sesionRepository;
        this.jwtService = jwtService;
        this.mailService = mailService;
        this.totp = totp;
        this.segundoFactor = segundoFactor;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void registrarCredenciales(Cliente cliente, String passwordPlano) {
        Login login = new Login();
        login.setCliente(cliente);
        login.setCorreoLogin(cliente.getCorreoElectronico());
        login.setNombreCifrado(cliente.getNombre());
        login.setPasswordHash(passwordEncoder.encode(passwordPlano));
        login.setSesionActiva(false);
        loginRepository.save(login);
    }

    @Override
    public LoginResponse iniciarSesion(String correoElectronico, String passwordPlano, String dispositivo) {
        Cliente cliente = clienteRepository.findByCorreoElectronico(correoElectronico)
                .filter(Cliente::getActivo)
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, MENSAJE_CREDENCIALES_INVALIDAS));

        Login login = loginRepository.findByClienteId(cliente.getId())
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, MENSAJE_CREDENCIALES_INVALIDAS));

        Optional.of(login.getPasswordHash())
                .filter(hash -> passwordEncoder.matches(passwordPlano, hash))
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, MENSAJE_CREDENCIALES_INVALIDAS));

        String dispositivoSesion = Optional.ofNullable(dispositivo).orElse(Sesion.DISPOSITIVO_WEB);
        String tokenTemporal = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(PREFIJO_PRIMER_PASO + tokenTemporal,
                cliente.getId() + SEPARADOR + dispositivoSesion, VIGENCIA_PRIMER_PASO);

        if (Boolean.TRUE.equals(login.getTotpActivo())) {
            return LoginResponse.pedirCodigo(tokenTemporal);
        }
        // Aun no conecta su app: se le da el QR. Si ya se le habia dado uno
        // (por ejemplo, cerro la pantalla sin terminar) se reutiliza el mismo
        // secreto, por si ya lo habia escaneado.
        if (login.getTotpSecreto() == null) {
            login.setTotpSecreto(totp.generarSecreto());
            loginRepository.save(login);
        }
        String uri = totp.uri(cliente.getCorreoElectronico(), login.getTotpSecreto());
        log.info("Primer inicio de sesion sin app de autenticacion, se manda el QR. clienteId={}", cliente.getId());
        return LoginResponse.configurar(tokenTemporal, login.getTotpSecreto(), uri, CodigoQr.comoDataUri(uri));
    }

    @Override
    public LoginResponse completarInicioSesion(String tokenTemporal, String codigo) {
        String clave = PREFIJO_PRIMER_PASO + tokenTemporal;
        String pendiente = redisTemplate.opsForValue().get(clave);
        if (pendiente == null || !pendiente.contains(SEPARADOR)) {
            throw new NegocioException(HttpStatus.UNAUTHORIZED,
                    "El inicio de sesion vencio. Escribe de nuevo tu correo y contrasena.");
        }
        Integer clienteId = Integer.valueOf(pendiente.substring(0, pendiente.indexOf(SEPARADOR)));
        String dispositivo = pendiente.substring(pendiente.indexOf(SEPARADOR) + 1);

        Login login = loginRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, MENSAJE_CREDENCIALES_INVALIDAS));
        segundoFactor.verificar(login, codigo);
        redisTemplate.delete(clave);

        Cliente cliente = clienteRepository.findById(clienteId)
                .filter(Cliente::getActivo)
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, MENSAJE_CREDENCIALES_INVALIDAS));
        return new LoginResponse(abrirSesion(cliente, dispositivo));
    }

    /**
     * Una sola sesion por cliente: las que tuviera abiertas (en cualquier
     * dispositivo) se cierran con motivo OTRO_DISPOSITIVO, para que ese
     * dispositivo sepa por que se le cerro, y se avisa por correo.
     */
    private String abrirSesion(Cliente cliente, String dispositivo) {
        List<Sesion> anteriores = sesionRepository.findByClienteIdAndActivaTrueOrderByFechaInicioDesc(cliente.getId());
        anteriores.forEach(sesion -> sesion.cerrar(Sesion.CERRADA_POR_OTRO_DISPOSITIVO));
        sesionRepository.saveAll(anteriores);

        Sesion sesion = new Sesion();
        sesion.setClienteId(cliente.getId());
        sesion.setIdentificador(UUID.randomUUID().toString());
        sesion.setDispositivo(dispositivo);
        sesion.setJwtToken(jwtService.generarToken(
                cliente.getId(), cliente.getCorreoElectronico(), sesion.getIdentificador()));
        sesionRepository.save(sesion);

        if (!anteriores.isEmpty()) {
            avisarNuevoInicioDeSesion(cliente, dispositivo);
        }
        log.info("Sesion iniciada. clienteId={}, dispositivo={}, sesionesCerradas={}",
                cliente.getId(), dispositivo, anteriores.size());
        return sesion.getJwtToken();
    }

    @Override
    public void cambiarPassword(Integer clienteId, String passwordActual, String passwordNueva) {
        Login login = loginRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new NegocioException(HttpStatus.NOT_FOUND, "El cliente no tiene credenciales"));
        if (!passwordEncoder.matches(passwordActual, login.getPasswordHash())) {
            throw new NegocioException(HttpStatus.UNAUTHORIZED, "La contrasena actual no es correcta");
        }
        login.setPasswordHash(passwordEncoder.encode(passwordNueva));
        loginRepository.save(login);
        log.info("Contrasena cambiada. clienteId={}", clienteId);
    }

    /**
     * La alerta es informativa: si el correo falla no se le niega el inicio
     * de sesion al cliente (ademas cada app muestra el aviso por su cuenta
     * consultando las sesiones activas).
     */
    private void avisarNuevoInicioDeSesion(Cliente cliente, String dispositivo) {
        try {
            mailService.enviarAlertaInicioSesion(
                    cliente.getCorreoElectronico(), dispositivo, LocalDateTime.now(ZonaHoraria.MEXICO));
        } catch (MailException e) {
            log.warn("No se pudo enviar la alerta de inicio de sesion. clienteId={}", cliente.getId(), e);
        }
    }

    @Override
    public void cerrarSesion(Integer clienteId, String sesionId) {
        sesionRepository.findByIdentificador(sesionId)
                .filter(sesion -> sesion.getClienteId().equals(clienteId))
                .ifPresent(sesion -> {
                    sesion.cerrar(Sesion.CERRADA_POR_EL_CLIENTE);
                    sesionRepository.save(sesion);
                });
        log.info("Sesion cerrada. clienteId={}", clienteId);
    }

    @Override
    public void cerrarTodasLasSesiones(Integer clienteId) {
        List<Sesion> sesiones = sesionRepository.findByClienteIdAndActivaTrueOrderByFechaInicioDesc(clienteId);
        sesiones.forEach(sesion -> sesion.cerrar(Sesion.CERRADA_POR_BAJA));
        sesionRepository.saveAll(sesiones);
        log.info("Sesiones cerradas. clienteId={}, total={}", clienteId, sesiones.size());
    }

    @Override
    public List<SesionResponse> obtenerSesionesActivas(Integer clienteId, String sesionActualId) {
        return sesionRepository.findByClienteIdAndActivaTrueOrderByFechaInicioDesc(clienteId).stream()
                .map(sesion -> new SesionResponse(
                        sesion.getDispositivo(),
                        sesion.getFechaInicio(),
                        sesion.getFechaUltimoAcceso(),
                        sesion.getIdentificador().equals(sesionActualId)))
                .toList();
    }

    @Override
    @Scheduled(cron = "${security.session.check-cron:0 * * * * *}")
    public void cerrarSesionesInactivas() {
        LocalDateTime limite = LocalDateTime.now(ZonaHoraria.MEXICO).minusMinutes(inactividadMinutos);
        List<Sesion> sesionesInactivas = sesionRepository.findByActivaTrueAndFechaUltimoAccesoBefore(limite);

        sesionesInactivas.forEach(sesion -> sesion.cerrar(Sesion.CERRADA_POR_INACTIVIDAD));
        sesionRepository.saveAll(sesionesInactivas);

        log.info("Revision de sesiones inactivas completada. sesiones cerradas={}", sesionesInactivas.size());
    }
}
