package com.proyecto.servicios.security;

import com.proyecto.servicios.entity.clientes.Cliente;
import com.proyecto.servicios.entity.clientes.Login;
import com.proyecto.servicios.exception.NegocioException;
import com.proyecto.servicios.repositorys.clientes.LoginRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SegundoFactorTest {

    private static final String SECRETO = "JBSWY3DPEHPK3PXP";

    @Mock
    private LoginRepository loginRepository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valores;

    private final Totp totp = new Totp(Clock.fixed(Instant.ofEpochSecond(1_700_000_000L), ZoneOffset.UTC));
    private SegundoFactor segundoFactor;
    private Login login;

    @BeforeEach
    void setUp() {
        segundoFactor = new SegundoFactor(loginRepository, totp, redisTemplate);
        Cliente cliente = new Cliente();
        cliente.setId(7);
        login = new Login();
        login.setCliente(cliente);
        login.setTotpSecreto(SECRETO);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valores);
    }

    private String codigoActual() {
        return totp.codigo(SECRETO, totp.periodoActual());
    }

    @Test
    void codigoCorrecto_dejaLaAppConectadaYOlvidaLosIntentos() {
        when(loginRepository.findByClienteId(7)).thenReturn(Optional.of(login));

        segundoFactor.verificar(7, codigoActual());

        assertThat(login.getTotpActivo()).isTrue();
        assertThat(login.getTotpUltimoPeriodo()).isEqualTo(totp.periodoActual());
        verify(loginRepository).save(login);
        verify(redisTemplate).delete("2fa:intentos:7");
    }

    @Test
    void codigoIncorrecto_cuentaElIntentoYLanza401() {
        when(valores.get("2fa:intentos:7")).thenReturn("2");

        assertThatThrownBy(() -> segundoFactor.verificar(login, "000000"))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
        verify(valores).set("2fa:intentos:7", "3", Duration.ofMinutes(5));
        verify(loginRepository, never()).save(any());
    }

    @Test
    void mismoCodigoDosVeces_laSegundaNoSeAcepta() {
        String codigo = codigoActual();
        segundoFactor.verificar(login, codigo);

        assertThatThrownBy(() -> segundoFactor.verificar(login, codigo))
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
    }

    @Test
    void trasCincoErrores_bloqueaAunqueElCodigoSeaCorrecto() {
        when(valores.get("2fa:intentos:7")).thenReturn(String.valueOf(SegundoFactor.MAXIMO_INTENTOS));

        assertThatThrownBy(() -> segundoFactor.verificar(login, codigoActual()))
                .hasFieldOrPropertyWithValue("status", HttpStatus.TOO_MANY_REQUESTS);
        verify(loginRepository, never()).save(any());
    }

    @Test
    void contadorIlegible_cuentaComoCero() {
        when(valores.get("2fa:intentos:7")).thenReturn("x");

        assertThatThrownBy(() -> segundoFactor.verificar(login, "000000"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
        verify(valores).set("2fa:intentos:7", "1", Duration.ofMinutes(5));
    }

    @Test
    void clienteSinCredenciales_lanza401() {
        when(loginRepository.findByClienteId(8)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> segundoFactor.verificar(8, "123456"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
    }
}
