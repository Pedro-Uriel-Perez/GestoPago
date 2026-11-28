package com.proyecto.servicios.security;

import com.proyecto.servicios.entity.clientes.Login;
import com.proyecto.servicios.exception.NegocioException;
import com.proyecto.servicios.repositorys.clientes.LoginRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.OptionalLong;

/**
 * Revisa el codigo de 6 digitos de la app de autenticacion del cliente
 * (inicio de sesion, compras, cambio de correo o contrasena). Tras
 * {@value #MAXIMO_INTENTOS} codigos incorrectos se bloquea 5 minutos, para
 * que no se puedan probar los millones de combinaciones.
 */
@Component
@Slf4j
public class SegundoFactor {

    static final int MAXIMO_INTENTOS = 5;
    private static final Duration BLOQUEO = Duration.ofMinutes(5);
    private static final String PREFIJO_INTENTOS = "2fa:intentos:";

    private final LoginRepository loginRepository;
    private final Totp totp;
    private final StringRedisTemplate redisTemplate;

    public SegundoFactor(LoginRepository loginRepository, Totp totp, StringRedisTemplate redisTemplate) {
        this.loginRepository = loginRepository;
        this.totp = totp;
        this.redisTemplate = redisTemplate;
    }

    /** Lanza 401 si el codigo no es correcto y 429 si ya se equivoco demasiadas veces. */
    public void verificar(Integer clienteId, String codigo) {
        Login login = loginRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new NegocioException(HttpStatus.UNAUTHORIZED, "El cliente no tiene credenciales"));
        verificar(login, codigo);
    }

    /**
     * Si es el primer codigo correcto, deja la app como conectada
     * (totpActivo). El periodo usado se guarda para no aceptar el mismo
     * codigo otra vez.
     */
    public void verificar(Login login, String codigo) {
        Integer clienteId = login.getCliente().getId();
        String claveIntentos = PREFIJO_INTENTOS + clienteId;
        int intentos = leerIntentos(claveIntentos);
        if (intentos >= MAXIMO_INTENTOS) {
            throw new NegocioException(HttpStatus.TOO_MANY_REQUESTS,
                    "Escribiste demasiados codigos incorrectos. Espera 5 minutos e intenta de nuevo.");
        }

        OptionalLong periodo = totp.verificar(login.getTotpSecreto(), codigo, login.getTotpUltimoPeriodo());
        if (periodo.isEmpty()) {
            redisTemplate.opsForValue().set(claveIntentos, String.valueOf(intentos + 1), BLOQUEO);
            log.info("Codigo de verificacion incorrecto. clienteId={}, intento={}", clienteId, intentos + 1);
            throw new NegocioException(HttpStatus.UNAUTHORIZED,
                    "El codigo de verificacion no es correcto. Escribe el que muestra ahora tu app de autenticacion.");
        }

        login.setTotpUltimoPeriodo(periodo.getAsLong());
        login.setTotpActivo(true);
        loginRepository.save(login);
        redisTemplate.delete(claveIntentos);
    }

    private int leerIntentos(String clave) {
        String valor = redisTemplate.opsForValue().get(clave);
        try {
            return valor == null ? 0 : Integer.parseInt(valor);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
