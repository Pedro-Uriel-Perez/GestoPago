package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.clientes.Cliente;
import com.proyecto.servicios.entity.clientes.Login;
import com.proyecto.servicios.entity.clientes.Sesion;
import com.proyecto.servicios.exception.NegocioException;
import com.proyecto.servicios.model.clientes.LoginResponse;
import com.proyecto.servicios.model.clientes.SesionResponse;
import com.proyecto.servicios.repositorys.clientes.ClienteRepository;
import com.proyecto.servicios.repositorys.clientes.LoginRepository;
import com.proyecto.servicios.repositorys.clientes.SesionRepository;
import com.proyecto.servicios.security.JwtService;
import com.proyecto.servicios.security.SegundoFactor;
import com.proyecto.servicios.security.Totp;
import com.proyecto.servicios.service.MailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailSendException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginServiceImplTest {

    private static final String CORREO = "cliente@correo.com";
    private static final String PASSWORD = "contrasena123";

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private LoginRepository loginRepository;

    @Mock
    private SesionRepository sesionRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private MailService mailService;

    @Mock
    private Totp totp;

    @Mock
    private SegundoFactor segundoFactor;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valores;

    @InjectMocks
    private LoginServiceImpl loginService;

    private Cliente cliente() {
        Cliente cliente = new Cliente();
        cliente.setId(1);
        cliente.setCorreoElectronico(CORREO);
        cliente.setNombre("Ana");
        return cliente;
    }

    private Sesion sesionActiva(String identificador, String dispositivo) {
        Sesion sesion = new Sesion();
        sesion.setClienteId(1);
        sesion.setIdentificador(identificador);
        sesion.setDispositivo(dispositivo);
        sesion.setJwtToken("token-" + identificador);
        sesion.setFechaInicio(LocalDateTime.of(2026, 11, 13, 10, 0));
        sesion.setFechaUltimoAcceso(LocalDateTime.of(2026, 11, 13, 10, 5));
        return sesion;
    }

    private Login loginConPassword() {
        Login login = new Login();
        login.setCliente(cliente());
        login.setPasswordHash(new BCryptPasswordEncoder().encode(PASSWORD));
        return login;
    }

    /** Correo y contrasena correctos; regresa el login para ajustar su 2FA. */
    private Login credencialesValidas() {
        Login login = loginConPassword();
        when(clienteRepository.findByCorreoElectronico(CORREO)).thenReturn(Optional.of(cliente()));
        when(loginRepository.findByClienteId(1)).thenReturn(Optional.of(login));
        when(redisTemplate.opsForValue()).thenReturn(valores);
        return login;
    }

    /** Ya paso el primer paso en el dispositivo indicado y el codigo es correcto. */
    private void segundoPasoListo(String dispositivo, List<Sesion> sesionesPrevias) {
        when(redisTemplate.opsForValue()).thenReturn(valores);
        when(valores.get("login:2fa:tok")).thenReturn("1|" + dispositivo);
        when(loginRepository.findByClienteId(1)).thenReturn(Optional.of(loginConPassword()));
        when(clienteRepository.findById(1)).thenReturn(Optional.of(cliente()));
        when(sesionRepository.findByClienteIdAndActivaTrueOrderByFechaInicioDesc(1)).thenReturn(sesionesPrevias);
        when(jwtService.generarToken(eq(1), eq(CORREO), anyString())).thenReturn("token-generado");
    }

    private Sesion sesionGuardada() {
        ArgumentCaptor<Sesion> captor = ArgumentCaptor.forClass(Sesion.class);
        verify(sesionRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void registrarCredenciales_guardaLoginConHashDeLaContrasenaYSesionInactiva() {
        loginService.registrarCredenciales(cliente(), PASSWORD);

        ArgumentCaptor<Login> captor = ArgumentCaptor.forClass(Login.class);
        verify(loginRepository).save(captor.capture());

        Login login = captor.getValue();
        assertThat(login.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(new BCryptPasswordEncoder().matches(PASSWORD, login.getPasswordHash())).isTrue();
        assertThat(login.getSesionActiva()).isFalse();
    }

    @Test
    void iniciarSesion_conAppConectada_pideElCodigoSinAbrirSesionTodavia() {
        Login login = credencialesValidas();
        login.setTotpActivo(true);
        login.setTotpSecreto("JBSWY3DPEHPK3PXP");

        LoginResponse respuesta = loginService.iniciarSesion(CORREO, PASSWORD, null);

        assertThat(respuesta.getPaso()).isEqualTo(LoginResponse.PASO_CODIGO);
        assertThat(respuesta.getJwt()).isNull();
        assertThat(respuesta.getQr()).isNull();
        verify(valores).set(eq("login:2fa:" + respuesta.getTokenTemporal()), eq("1|WEB"), any(Duration.class));
        verify(sesionRepository, never()).save(any());
    }

    @Test
    void iniciarSesion_sinAppConectada_creaElSecretoYMandaElQr() {
        Login login = credencialesValidas();
        when(totp.generarSecreto()).thenReturn("JBSWY3DPEHPK3PXP");
        when(totp.uri(CORREO, "JBSWY3DPEHPK3PXP")).thenReturn("otpauth://totp/GestoPago:cliente?secret=JBSWY3DPEHPK3PXP");

        LoginResponse respuesta = loginService.iniciarSesion(CORREO, PASSWORD, "MOVIL");

        assertThat(respuesta.getPaso()).isEqualTo(LoginResponse.PASO_CONFIGURAR);
        assertThat(respuesta.getSecreto()).isEqualTo("JBSWY3DPEHPK3PXP");
        assertThat(respuesta.getUriOtpauth()).startsWith("otpauth://totp/");
        assertThat(respuesta.getQr()).startsWith("data:image/png;base64,");
        assertThat(login.getTotpSecreto()).isEqualTo("JBSWY3DPEHPK3PXP");
        verify(loginRepository).save(login);
    }

    @Test
    void iniciarSesion_sinAppConectadaPeroConQrPrevio_reutilizaElMismoSecreto() {
        Login login = credencialesValidas();
        login.setTotpSecreto("JBSWY3DPEHPK3PXP");
        when(totp.uri(CORREO, "JBSWY3DPEHPK3PXP")).thenReturn("otpauth://totp/x");

        loginService.iniciarSesion(CORREO, PASSWORD, "WEB");

        verify(totp, never()).generarSecreto();
        verify(loginRepository, never()).save(any());
    }

    @Test
    void completarInicioSesion_primeraSesion_abreLaSesionSinMandarAlerta() {
        segundoPasoListo("WEB", List.of());

        LoginResponse respuesta = loginService.completarInicioSesion("tok", "123456");

        assertThat(respuesta.getPaso()).isEqualTo(LoginResponse.PASO_LISTO);
        assertThat(respuesta.getJwt()).isEqualTo("token-generado");
        Sesion sesion = sesionGuardada();
        assertThat(sesion.getDispositivo()).isEqualTo("WEB");
        assertThat(sesion.getActiva()).isTrue();
        assertThat(sesion.getIdentificador()).hasSize(36);
        verify(redisTemplate).delete("login:2fa:tok");
        verify(mailService, never()).enviarAlertaInicioSesion(any(), any(), any());
    }

    @Test
    void completarInicioSesion_enMovilConSesionWebAbierta_cierraLaWebYMandaAlerta() {
        Sesion web = sesionActiva("sid-web", "WEB");
        segundoPasoListo("MOVIL", List.of(web));

        loginService.completarInicioSesion("tok", "123456");

        assertThat(web.getActiva()).isFalse();
        assertThat(web.getJwtToken()).isNull();
        assertThat(web.getMotivoCierre()).isEqualTo(Sesion.CERRADA_POR_OTRO_DISPOSITIVO);
        verify(sesionRepository).saveAll(List.of(web));
        assertThat(sesionGuardada().getDispositivo()).isEqualTo("MOVIL");
        verify(mailService).enviarAlertaInicioSesion(eq(CORREO), eq("MOVIL"), any(LocalDateTime.class));
    }

    @Test
    void completarInicioSesion_siFallaElCorreoDeAlerta_igualEntregaElToken() {
        segundoPasoListo("MOVIL", List.of(sesionActiva("sid-web", "WEB")));
        doThrow(new MailSendException("smtp caido"))
                .when(mailService).enviarAlertaInicioSesion(any(), any(), any());

        assertThat(loginService.completarInicioSesion("tok", "123456").getJwt()).isEqualTo("token-generado");
    }

    @Test
    void completarInicioSesion_conCodigoIncorrecto_noAbreSesion() {
        when(redisTemplate.opsForValue()).thenReturn(valores);
        when(valores.get("login:2fa:tok")).thenReturn("1|WEB");
        Login login = loginConPassword();
        when(loginRepository.findByClienteId(1)).thenReturn(Optional.of(login));
        doThrow(new NegocioException(HttpStatus.UNAUTHORIZED, "El codigo de verificacion no es correcto"))
                .when(segundoFactor).verificar(login, "000000");

        assertThatThrownBy(() -> loginService.completarInicioSesion("tok", "000000"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
        verify(sesionRepository, never()).save(any());
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    void completarInicioSesion_conTokenVencido_lanza401() {
        when(redisTemplate.opsForValue()).thenReturn(valores);
        when(valores.get("login:2fa:viejo")).thenReturn(null);

        assertThatThrownBy(() -> loginService.completarInicioSesion("viejo", "123456"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED)
                .hasMessageContaining("vencio");
    }

    @Test
    void cambiarPassword_conLaActualCorrecta_guardaElNuevoHash() {
        Login login = loginConPassword();
        when(loginRepository.findByClienteId(1)).thenReturn(Optional.of(login));

        loginService.cambiarPassword(1, PASSWORD, "nuevaContrasena1");

        assertThat(new BCryptPasswordEncoder().matches("nuevaContrasena1", login.getPasswordHash())).isTrue();
        verify(loginRepository).save(login);
    }

    @Test
    void cambiarPassword_conLaActualIncorrecta_lanza401SinGuardar() {
        when(loginRepository.findByClienteId(1)).thenReturn(Optional.of(loginConPassword()));

        assertThatThrownBy(() -> loginService.cambiarPassword(1, "equivocada", "nuevaContrasena1"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
        verify(loginRepository, never()).save(any());
    }

    @Test
    void iniciarSesion_contrasenaIncorrecta_lanzaError401() {
        Login login = new Login();
        login.setPasswordHash(new BCryptPasswordEncoder().encode(PASSWORD));
        when(clienteRepository.findByCorreoElectronico(CORREO)).thenReturn(Optional.of(cliente()));
        when(loginRepository.findByClienteId(1)).thenReturn(Optional.of(login));

        assertThatThrownBy(() -> loginService.iniciarSesion(CORREO, "contrasena-equivocada", "WEB"))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
        verify(sesionRepository, never()).save(any());
    }

    @Test
    void iniciarSesion_clienteSinRegistroDeLogin_lanzaError401() {
        when(clienteRepository.findByCorreoElectronico(CORREO)).thenReturn(Optional.of(cliente()));
        when(loginRepository.findByClienteId(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> loginService.iniciarSesion(CORREO, PASSWORD, "WEB"))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
    }

    @Test
    void iniciarSesion_clienteInexistente_lanzaError401() {
        when(clienteRepository.findByCorreoElectronico("no-existe@correo.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> loginService.iniciarSesion("no-existe@correo.com", "cualquier-cosa", "WEB"))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
    }

    @Test
    void iniciarSesion_clienteDadoDeBaja_lanzaError401() {
        Cliente inactivo = cliente();
        inactivo.setActivo(false);
        when(clienteRepository.findByCorreoElectronico(CORREO)).thenReturn(Optional.of(inactivo));

        assertThatThrownBy(() -> loginService.iniciarSesion(CORREO, PASSWORD, "WEB"))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);
    }

    @Test
    void cerrarSesion_cierraSoloLaSesionIndicada() {
        Sesion movil = sesionActiva("sid-movil", "MOVIL");
        when(sesionRepository.findByIdentificador("sid-movil")).thenReturn(Optional.of(movil));

        loginService.cerrarSesion(1, "sid-movil");

        assertThat(movil.getActiva()).isFalse();
        assertThat(movil.getJwtToken()).isNull();
        verify(sesionRepository).save(movil);
    }

    @Test
    void cerrarSesion_deOtroCliente_noLaToca() {
        Sesion ajena = sesionActiva("sid-ajena", "WEB");
        when(sesionRepository.findByIdentificador("sid-ajena")).thenReturn(Optional.of(ajena));

        loginService.cerrarSesion(99, "sid-ajena");

        assertThat(ajena.getActiva()).isTrue();
        verify(sesionRepository, never()).save(any());
    }

    @Test
    void cerrarTodasLasSesiones_cierraWebYMovil() {
        Sesion web = sesionActiva("sid-web", "WEB");
        Sesion movil = sesionActiva("sid-movil", "MOVIL");
        when(sesionRepository.findByClienteIdAndActivaTrueOrderByFechaInicioDesc(1)).thenReturn(List.of(web, movil));

        loginService.cerrarTodasLasSesiones(1);

        assertThat(web.getActiva()).isFalse();
        assertThat(movil.getActiva()).isFalse();
        verify(sesionRepository).saveAll(List.of(web, movil));
    }

    @Test
    void obtenerSesionesActivas_marcaCualEsLaSesionActual() {
        when(sesionRepository.findByClienteIdAndActivaTrueOrderByFechaInicioDesc(1))
                .thenReturn(List.of(sesionActiva("sid-movil", "MOVIL"), sesionActiva("sid-web", "WEB")));

        List<SesionResponse> sesiones = loginService.obtenerSesionesActivas(1, "sid-web");

        assertThat(sesiones).hasSize(2);
        assertThat(sesiones.get(0).getDispositivo()).isEqualTo("MOVIL");
        assertThat(sesiones.get(0).isActual()).isFalse();
        assertThat(sesiones.get(1).getDispositivo()).isEqualTo("WEB");
        assertThat(sesiones.get(1).isActual()).isTrue();
        assertThat(sesiones.get(1).getFechaInicio()).isEqualTo(LocalDateTime.of(2026, 11, 13, 10, 0));
    }

    @Test
    void cerrarSesionesInactivas_cierraLasQueSuperanElUmbral() {
        ReflectionTestUtils.setField(loginService, "inactividadMinutos", 5L);
        Sesion inactiva = sesionActiva("sid-web", "WEB");
        when(sesionRepository.findByActivaTrueAndFechaUltimoAccesoBefore(any())).thenReturn(List.of(inactiva));

        loginService.cerrarSesionesInactivas();

        assertThat(inactiva.getActiva()).isFalse();
        assertThat(inactiva.getJwtToken()).isNull();
        verify(sesionRepository).saveAll(List.of(inactiva));
    }
}
