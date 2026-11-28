package com.proyecto.servicios.service.Impl;

import org.springframework.http.HttpStatus;
import com.proyecto.servicios.exception.NegocioException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.client.GestoPagoSenTxClient;
import com.proyecto.servicios.entity.clientes.Cliente;
import com.proyecto.servicios.entity.clientes.Cuenta;
import com.proyecto.servicios.entity.clientes.Saldo;
import com.proyecto.servicios.config.GestoPagoCatalogo;
import com.proyecto.servicios.entity.compras.ConciliacionPendiente;
import com.proyecto.servicios.entity.compras.Pago;
import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.model.compras.CompraConfirmarRequest;
import com.proyecto.servicios.model.compras.CompraIniciadaResponse;
import com.proyecto.servicios.model.compras.CompraPendiente;
import com.proyecto.servicios.model.compras.CompraRequest;
import com.proyecto.servicios.model.compras.CompraResultadoResponse;
import com.proyecto.servicios.model.compras.PagoResponse;
import com.proyecto.servicios.model.compras.ReferenciaVerificadaResponse;
import com.proyecto.servicios.model.compras.VerificarReferenciaRequest;
import com.proyecto.servicios.model.gestopago.GestoPagoSenTxResponse;
import com.proyecto.servicios.model.productlist.MensajeExternoDTO;
import com.proyecto.servicios.repositorys.clientes.CuentaRepository;
import com.proyecto.servicios.repositorys.clientes.SaldoRepository;
import com.proyecto.servicios.repositorys.compras.ConciliacionPendienteRepository;
import com.proyecto.servicios.repositorys.compras.PagoRepository;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoProductoRepository;
import com.proyecto.servicios.security.GestoPagoAesCipher;
import com.proyecto.servicios.security.SegundoFactor;
import com.proyecto.servicios.service.MailService;
import feign.FeignException;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompraServiceImplTest {

    private static final Integer CLIENTE_ID = 10;
    private static final Integer CUENTA_ID = 5;
    private static final String OPERACION_ID = "abc";

    @Mock
    private CuentaRepository cuentaRepository;

    @Mock
    private SaldoRepository saldoRepository;

    @Mock
    private GestoPagoProductoRepository productoRepository;

    @Mock
    private ConciliacionPendienteRepository conciliacionRepository;

    @Mock
    private PagoRepository pagoRepository;

    @Mock
    private EvidenciaGestoPago bitacora;

    @Mock
    private GestoPagoSenTxClient senTxClient;

    @Mock
    private GestoPagoAesCipher cipher;

    @Mock
    private MailService mailService;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private SegundoFactor segundoFactor;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private CompraServiceImpl compraService;

    @BeforeEach
    void setUp() {
        compraService = new CompraServiceImpl(cuentaRepository, saldoRepository, productoRepository,
                conciliacionRepository, pagoRepository, new GestoPagoCatalogo("https://imagenes.test"),
                bitacora, senTxClient, cipher, mailService, redisTemplate, objectMapper, segundoFactor);
        lenient().when(bitacora.registrar(anyString(), any(), any(), any())).thenAnswer(inv ->
                inv.<java.util.function.Supplier<GestoPagoSenTxResponse>>getArgument(3).get());
        ReflectionTestUtils.setField(compraService, "unidad", "083");
        ReflectionTestUtils.setField(compraService, "dispositivo", "GPS83-TPV-17");
        ReflectionTestUtils.setField(compraService, "exigirValidacionDeReferencia", true);
        lenient().when(pagoRepository.save(any(Pago.class))).thenAnswer(inv -> {
            Pago pago = inv.getArgument(0);
            pago.setId(77);
            return pago;
        });
    }

    // ---------- helpers ----------

    private Cliente clienteActivo() {
        Cliente cliente = new Cliente();
        cliente.setId(CLIENTE_ID);
        cliente.setActivo(true);
        cliente.setCorreoElectronico("cliente@correo.com");
        cliente.setNombre("Ana");
        cliente.setApellidoPaterno("Lopez");
        cliente.setApellidoMaterno("Diaz");
        return cliente;
    }

    private Cuenta cuentaDe(Cliente cliente) {
        Cuenta cuenta = new Cuenta();
        cuenta.setId(CUENTA_ID);
        cuenta.setNumeroCuenta("1234567890");
        cuenta.setCliente(cliente);
        return cuenta;
    }

    private GestoPagoProducto productoRecargaDe10Pesos() {
        GestoPagoProducto producto = new GestoPagoProducto();
        producto.setIdProducto(582);
        producto.setIdServicio(133);
        producto.setTipoFront(1);
        producto.setPrecio("10.0");
        return producto;
    }

    private Saldo saldoDe(String monto) {
        Saldo saldo = new Saldo();
        saldo.setMonto(new BigDecimal(monto));
        return saldo;
    }

    private CompraRequest requestRecarga(BigDecimal monto) {
        CompraRequest request = new CompraRequest();
        request.setNumeroCuenta("1234567890");
        request.setIdProducto(582);
        request.setMonto(monto);
        request.setTelefono("5555555551");
        return request;
    }

    private CompraConfirmarRequest confirmarConPin(String pin) {
        CompraConfirmarRequest request = new CompraConfirmarRequest();
        request.setOperacionId(OPERACION_ID);
        request.setCodigoVerificacion(pin);
        return request;
    }

    private void prepararPendienteEnRedis() throws Exception {
        CompraPendiente pendiente = new CompraPendiente(CLIENTE_ID, CUENTA_ID, 582, 133, "5555555551", null, null,
                "UPC123", "083", "20220101235900", BigDecimal.TEN);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("compra:pendiente:" + OPERACION_ID)).thenReturn(objectMapper.writeValueAsString(pendiente));
    }

    private GestoPagoSenTxResponse respuestaGestoPago(String codigo, String texto) {
        MensajeExternoDTO mensaje = new MensajeExternoDTO();
        mensaje.setCodigo(codigo);
        mensaje.setTexto(texto);
        GestoPagoSenTxResponse respuesta = new GestoPagoSenTxResponse();
        respuesta.setMensaje(mensaje);
        respuesta.setNumAutorizacion("AUTH123");
        respuesta.setIdTx("999");
        return respuesta;
    }

    private void prepararCuentaBloqueadaConSaldo(String saldo) {
        when(cuentaRepository.findWithLockingById(CUENTA_ID)).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        when(redisTemplate.hasKey("compra:pendiente:" + OPERACION_ID)).thenReturn(true);
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID))
                .thenReturn(Optional.of(saldoDe(saldo)));
    }

    private void reservaDeCuentaDisponible() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("compra:cuenta-activa:" + CUENTA_ID), anyString(), any())).thenReturn(true);
    }

    // ---------- iniciarCompra ----------

    @Test
    void iniciarCompra_cuentaDeOtroCliente_lanzaError403() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));

        CompraRequest solicitud = requestRecarga(BigDecimal.TEN);
        assertThatThrownBy(() -> compraService.iniciarCompra(solicitud, 999))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN);

    }

    @Test
    void iniciarCompra_clienteInactivo_lanzaError403() {
        Cliente cliente = clienteActivo();
        cliente.setActivo(false);
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(cliente)));

        CompraRequest solicitud = requestRecarga(BigDecimal.TEN);
        assertThatThrownBy(() -> compraService.iniciarCompra(solicitud, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN);

        verify(productoRepository, never()).findByIdProducto(any());
    }

    @Test
    void iniciarCompra_cuentaNoExiste_lanzaError404() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.empty());

        CompraRequest solicitud = requestRecarga(BigDecimal.TEN);
        assertThatThrownBy(() -> compraService.iniciarCompra(solicitud, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
    }

    @Test
    void iniciarCompra_yaHayUnaCompraPendienteEnLaCuenta_lanzaError409() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("compra:cuenta-activa:" + CUENTA_ID), anyString(), any())).thenReturn(false);

        CompraRequest solicitud = requestRecarga(BigDecimal.TEN);
        assertThatThrownBy(() -> compraService.iniciarCompra(solicitud, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);

        verify(productoRepository, never()).findByIdProducto(any());
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    void iniciarCompra_productoNoExiste_lanzaExcepcionYLiberaLaReservaDeLaCuenta() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.empty());

        CompraRequest solicitud = requestRecarga(BigDecimal.TEN);
        assertThatThrownBy(() -> compraService.iniciarCompra(solicitud, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);

        verify(redisTemplate).delete("compra:cuenta-activa:" + CUENTA_ID);
    }

    @Test
    void iniciarCompra_montoDistintoAlPrecioDelCatalogo_lanzaError400() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(productoRecargaDe10Pesos()));

        CompraRequest solicitud = requestRecarga(new BigDecimal("1.00"));
        assertThatThrownBy(() -> compraService.iniciarCompra(solicitud, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("catalogo");

        verify(saldoRepository, never()).findFirstByCuentaIdOrderByIdDesc(any());
        verify(redisTemplate).delete("compra:cuenta-activa:" + CUENTA_ID);
    }

    @Test
    void iniciarCompra_pagoDeServicio_aceptaMontoLibreSinCompararConCatalogo() {
        GestoPagoProducto servicio = productoRecargaDe10Pesos();
        servicio.setTipoFront(2);
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(servicio));
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID))
                .thenReturn(Optional.of(saldoDe("1000.00")));

        CompraRequest request = requestRecarga(new BigDecimal("357.40"));
        request.setTelefono(null);
        request.setReferencia("40425475190118187271");

        CompraIniciadaResponse resultado = compraService.iniciarCompra(request, CLIENTE_ID);

        assertThat(resultado.getOperacionId()).isNotBlank();
    }

    @Test
    void iniciarCompra_saldoInsuficiente_lanzaExcepcionYLiberaLaReservaDeLaCuenta() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(productoRecargaDe10Pesos()));
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID)).thenReturn(Optional.empty());

        CompraRequest solicitud = requestRecarga(BigDecimal.TEN);
        assertThatThrownBy(() -> compraService.iniciarCompra(solicitud, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);

        verify(redisTemplate).delete("compra:cuenta-activa:" + CUENTA_ID);
    }

    @Test
    void iniciarCompra_productoTipoFront1SinTelefono_lanzaError400() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(productoRecargaDe10Pesos()));
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID))
                .thenReturn(Optional.of(saldoDe("100.00")));

        CompraRequest request = requestRecarga(BigDecimal.TEN);
        request.setTelefono(null);

        assertThatThrownBy(() -> compraService.iniciarCompra(request, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
    }

    @Test
    void iniciarCompra_datosValidos_reservaLaCuentaYGuardaPendienteSinMandarCorreo() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(productoRecargaDe10Pesos()));
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID))
                .thenReturn(Optional.of(saldoDe("100.00")));

        CompraIniciadaResponse resultado = compraService.iniciarCompra(requestRecarga(BigDecimal.TEN), CLIENTE_ID);

        assertThat(resultado.getOperacionId()).isNotBlank();
        verify(valueOperations).setIfAbsent(eq("compra:cuenta-activa:" + CUENTA_ID), eq(resultado.getOperacionId()), any());
        verify(valueOperations).set(eq("compra:pendiente:" + resultado.getOperacionId()), anyString(), any());
        verify(redisTemplate, never()).delete(anyString());
        verifyNoInteractions(mailService);
        assertThat(resultado.getMensaje()).contains("app de autenticacion");
    }

    // ---------- confirmarCompra ----------

    @Test
    void confirmarCompra_operacionNoExiste_lanzaError404() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("compra:pendiente:" + OPERACION_ID)).thenReturn(null);

        CompraConfirmarRequest confirmacion = confirmarConPin("123456");
        assertThatThrownBy(() -> compraService.confirmarCompra(confirmacion, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
    }

    @Test
    void confirmarCompra_operacionDeOtroCliente_lanzaError403() throws Exception {
        prepararPendienteEnRedis();

        CompraConfirmarRequest confirmacion = confirmarConPin("111111");
        assertThatThrownBy(() -> compraService.confirmarCompra(confirmacion, 999))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN);

        verify(senTxClient, never()).sendTx(any());
    }

    @Test
    void confirmarCompra_codigoDeLaAppIncorrecto_lanzaError401SinLlamarAGestoPago() throws Exception {
        prepararPendienteEnRedis();
        when(cuentaRepository.findWithLockingById(CUENTA_ID)).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        when(redisTemplate.hasKey("compra:pendiente:" + OPERACION_ID)).thenReturn(true);
        doThrow(new NegocioException(HttpStatus.UNAUTHORIZED, "El codigo de verificacion no es correcto"))
                .when(segundoFactor).verificar(CLIENTE_ID, "999999");

        CompraConfirmarRequest confirmacion = confirmarConPin("999999");
        assertThatThrownBy(() -> compraService.confirmarCompra(confirmacion, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);

        verify(senTxClient, never()).sendTx(any());
    }

    @Test
    void confirmarCompra_dobleEnvioYaProcesadoPorLaPrimera_noLlamaAGestoPagoDeNuevo() throws Exception {
        prepararPendienteEnRedis();
        when(cuentaRepository.findWithLockingById(CUENTA_ID)).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        when(redisTemplate.hasKey("compra:pendiente:" + OPERACION_ID)).thenReturn(false);

        CompraConfirmarRequest confirmacion = confirmarConPin("111111");
        assertThatThrownBy(() -> compraService.confirmarCompra(confirmacion, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);

        verify(senTxClient, never()).sendTx(any());
        verify(saldoRepository, never()).save(any());
        // El doble envio no gasta el codigo de la app.
        verifyNoInteractions(segundoFactor);
    }

    @Test
    void confirmarCompra_saldoYaNoAlcanzaAlBloquearLaCuenta_noLlamaAGestoPago() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("5.00");

        CompraConfirmarRequest confirmacion = confirmarConPin("111111");
        assertThatThrownBy(() -> compraService.confirmarCompra(confirmacion, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);

        verify(senTxClient, never()).sendTx(any());
        verify(saldoRepository, never()).save(any());
        verify(redisTemplate).delete("compra:cuenta-activa:" + CUENTA_ID);
    }

    @Test
    void confirmarCompra_gestoPagoRechaza_regresaComprobanteRechazadoYLiberaLaCuenta() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        GestoPagoSenTxResponse rechazo = respuestaGestoPago("55", "Origen Valido");
        rechazo.setNumAutorizacion("-1");
        rechazo.setIdTx(null);
        when(senTxClient.sendTx(any())).thenReturn(rechazo);

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        assertThat(resultado.getEstado()).isEqualTo("RECHAZADO");
        assertThat(resultado.getMensaje()).isEqualTo("Origen Valido");
        assertThat(resultado.getNumeroAutorizacion()).isEqualTo("-1");
        assertThat(resultado.getSaldoRestante()).isNull();
        assertThat(resultado.getComprobante().getCodigoRespuesta()).isEqualTo("55");
        assertThat(resultado.getComprobante().getUpc()).isEqualTo("UPC123");
        verify(mailService).enviarComprobante(eq("cliente@correo.com"), any(PagoResponse.class));
        verify(saldoRepository, never()).save(any());
        verify(redisTemplate).delete("compra:pendiente:" + OPERACION_ID);
        verify(redisTemplate).delete("compra:cuenta-activa:" + CUENTA_ID);
    }

    @Test
    void confirmarCompra_exitosa_registraMovimientoYLiberaLaCuenta() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenReturn(respuestaGestoPago("01", "Operacion realizada con exito"));

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        assertThat(resultado.getNumeroAutorizacion()).isEqualTo("AUTH123");
        assertThat(resultado.getSaldoRestante()).isEqualTo("90.00");
        ArgumentCaptor<Saldo> movimiento = ArgumentCaptor.forClass(Saldo.class);
        verify(saldoRepository).save(movimiento.capture());
        assertThat(movimiento.getValue().getTipoMovimiento()).isEqualTo("COMPRA");
        verify(redisTemplate).delete("compra:pendiente:" + OPERACION_ID);
        verify(redisTemplate).delete("compra:cuenta-activa:" + CUENTA_ID);
        verify(senTxClient, never()).confirmTx(any());
    }

    @Test
    void confirmarCompra_timeoutEnSendTx_consultaConfirmTxYSiFueExitosaDescuentaSaldo() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenThrow(RetryableException.class);
        when(senTxClient.confirmTx(any())).thenReturn(respuestaGestoPago("01", "Operacion realizada con exito"));

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        assertThat(resultado.getSaldoRestante()).isEqualTo("90.00");
        verify(senTxClient).confirmTx(any());
        verify(saldoRepository).save(any());
    }

    @Test
    void confirmarCompra_errorDeServidorEnSendTx_tambienConsultaConfirmTx() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenThrow(FeignException.InternalServerError.class);
        when(senTxClient.confirmTx(any())).thenReturn(respuestaGestoPago("01", "Operacion realizada con exito"));

        compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        verify(senTxClient).confirmTx(any());
    }

    @Test
    void confirmarCompra_timeoutEnSendTxYConfirmTxDiceQueNoSeAplico_noDescuentaSaldo() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenThrow(RetryableException.class);
        when(senTxClient.confirmTx(any())).thenReturn(respuestaGestoPago("82", "La transaccion no ha sido registrada"));

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        assertThat(resultado.getEstado()).isEqualTo("RECHAZADO");
        verify(saldoRepository, never()).save(any());
    }

    @Test
    void confirmarCompra_timeoutEnSendTxYConfirmTx_registraConciliacionYNoLiberaLaCuenta() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenThrow(RetryableException.class);
        when(senTxClient.confirmTx(any())).thenThrow(RetryableException.class);

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        assertThat(resultado.getEstado()).isEqualTo("PENDIENTE");
        assertThat(resultado.getComprobante().getEstado()).isEqualTo("PENDIENTE");
        ArgumentCaptor<ConciliacionPendiente> conciliacion = ArgumentCaptor.forClass(ConciliacionPendiente.class);
        verify(conciliacionRepository).save(conciliacion.capture());
        assertThat(conciliacion.getValue().getUpc()).isEqualTo("UPC123");
        assertThat(conciliacion.getValue().getMonto()).isEqualByComparingTo(BigDecimal.TEN);
        verify(saldoRepository, never()).save(any());
        // La operacion ya no se puede volver a confirmar, pero la cuenta
        // sigue bloqueada hasta que expire: no se sabe si ya se cobro.
        verify(redisTemplate).delete("compra:pendiente:" + OPERACION_ID);
        verify(redisTemplate, never()).delete("compra:cuenta-activa:" + CUENTA_ID);
        verify(mailService).enviarComprobante(eq("cliente@correo.com"), any(PagoResponse.class));
    }

    // ---------- historial de pagos ----------

    private Pago pagoGuardado() {
        ArgumentCaptor<Pago> pago = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pago.capture());
        return pago.getValue();
    }

    @Test
    void confirmarCompra_exitosa_dejaElPagoEnElHistorialComoExitosoConSuFolio() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        GestoPagoProducto producto = productoRecargaDe10Pesos();
        producto.setProducto("Recarga $10");
        producto.setServicio("Telcel");
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(producto));
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenReturn(respuestaGestoPago("01", "Operacion realizada con exito"));

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        Pago pago = pagoGuardado();
        assertThat(resultado.getPagoId()).isEqualTo(77);
        assertThat(pago.getEstado()).isEqualTo("EXITOSO");
        assertThat(pago.getOperacionId()).isEqualTo(OPERACION_ID);
        assertThat(pago.getClienteId()).isEqualTo(CLIENTE_ID);
        assertThat(pago.getNombreProducto()).isEqualTo("Recarga $10");
        assertThat(pago.getNombreServicio()).isEqualTo("Telcel");
        assertThat(pago.getTelefono()).isEqualTo("5555555551");
        assertThat(pago.getMonto()).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(pago.getIdTransaccion()).isEqualTo("999");
        assertThat(pago.getNumeroAutorizacion()).isEqualTo("AUTH123");
        assertThat(pago.getCodigoRespuesta()).isEqualTo("01");
    }

    @Test
    void confirmarCompra_rechazoConVolcadoInterno_muestraSoloElMensajeDeGestoPago() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        GestoPagoSenTxResponse rechazo = respuestaGestoPago("55", "{validationCompleted=false, "
                + "codigoDispositivo=GPS83-TPV-17, IP=74.220.48.71, isValid=false, validIPS=(83): , (83) "
                + "[163.192.134.186],[44.205.98.58], message=Origen Valido, idDistribuidor=83}");
        rechazo.setNumAutorizacion("-1");
        when(senTxClient.sendTx(any())).thenReturn(rechazo);

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        assertThat(resultado.getMensaje()).isEqualTo("Origen Valido");
        assertThat(resultado.getComprobante().getMensaje()).isEqualTo("Origen Valido");
        assertThat(pagoGuardado().getMensaje()).isEqualTo("Origen Valido");
    }

    @Test
    void mensajeLegible_recortaTextosMuyLargosYDejaLosNormales() {
        assertThat(CompraServiceImpl.mensajeLegible("Saldo insuficiente")).isEqualTo("Saldo insuficiente");
        assertThat(CompraServiceImpl.mensajeLegible("x".repeat(300))).hasSize(203).endsWith("...");
        assertThat(CompraServiceImpl.mensajeLegible(null)).isNull();
    }

    @Test
    void confirmarCompra_exitosa_regresaElComprobanteCompletoYLoMandaPorCorreo() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        GestoPagoProducto producto = productoRecargaDe10Pesos();
        producto.setProducto("Telcel $10");
        producto.setServicio("Telcel");
        producto.setLegend("Para aclaraciones llama al *264. Conserva tu comprobante de pago.");
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(producto));
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        GestoPagoSenTxResponse exito = respuestaGestoPago("01", "Operacion realizada con exito");
        exito.setComision("0.00");
        when(senTxClient.sendTx(any())).thenReturn(exito);

        CompraResultadoResponse resultado = compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        PagoResponse comprobante = resultado.getComprobante();
        assertThat(resultado.getEstado()).isEqualTo("EXITOSO");
        assertThat(comprobante.getId()).isEqualTo(77);
        assertThat(comprobante.getConcepto()).isEqualTo("Recarga de $10.00 Telcel");
        assertThat(comprobante.getNumeroAutorizacion()).isEqualTo("AUTH123");
        assertThat(comprobante.getUpc()).isEqualTo("UPC123");
        assertThat(comprobante.getHoraLocal()).isEqualTo("20220101235900");
        assertThat(comprobante.getUnidad()).isEqualTo("083");
        assertThat(comprobante.getDispositivo()).isEqualTo("GPS83-TPV-17");
        assertThat(comprobante.getComision()).isEqualTo("0.00");
        assertThat(comprobante.getLeyenda()).startsWith("Para aclaraciones");
        assertThat(comprobante.getCuenta()).isEqualTo("****7890");
        assertThat(comprobante.getCliente()).isEqualTo("Ana Lopez Diaz");
        verify(mailService).enviarComprobante("cliente@correo.com", comprobante);
    }

    @Test
    void confirmarCompra_tarjetaDeRegalo_guardaElCodigoDeCanjeYLaLeyendaDeLaRespuesta() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        GestoPagoSenTxResponse exito = respuestaGestoPago("01", "Operacion realizada con exito");
        exito.setPin("ABCD-1234");
        exito.setLegend("Canjea tu codigo en la tienda.");
        when(senTxClient.sendTx(any())).thenReturn(exito);

        compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        Pago pago = pagoGuardado();
        assertThat(pago.getCodigoCanje()).isEqualTo("ABCD-1234");
        assertThat(pago.getLeyenda()).isEqualTo("Canjea tu codigo en la tienda.");
    }

    @Test
    void confirmarCompra_gestoPagoRechaza_dejaElPagoComoRechazadoConElMotivo() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenReturn(respuestaGestoPago("02", "Saldo insuficiente"));

        compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        Pago pago = pagoGuardado();
        assertThat(pago.getEstado()).isEqualTo("RECHAZADO");
        assertThat(pago.getMensaje()).isEqualTo("Saldo insuficiente");
        assertThat(pago.getCodigoRespuesta()).isEqualTo("02");
    }

    @Test
    void confirmarCompra_resultadoNoConfirmado_dejaElPagoComoPendienteSinFolio() throws Exception {
        prepararPendienteEnRedis();
        prepararCuentaBloqueadaConSaldo("100.00");
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        when(senTxClient.sendTx(any())).thenThrow(RetryableException.class);
        when(senTxClient.confirmTx(any())).thenThrow(RetryableException.class);

        compraService.confirmarCompra(confirmarConPin("111111"), CLIENTE_ID);

        Pago pago = pagoGuardado();
        assertThat(pago.getEstado()).isEqualTo("PENDIENTE");
        assertThat(pago.getIdTransaccion()).isNull();
        assertThat(pago.getNumeroAutorizacion()).isNull();
    }

    @Test
    void obtenerHistorial_regresaLosPagosDelClienteConElLogoDelProveedor() {
        Pago pago = new Pago();
        pago.setId(5);
        pago.setIdServicio(133);
        pago.setNombreServicio("Telcel");
        pago.setEstado("EXITOSO");
        pago.setMonto(BigDecimal.TEN);
        pago.setReferencia("REF1");
        pago.setIdTransaccion("999");
        when(pagoRepository.findByClienteIdOrderByIdDesc(CLIENTE_ID)).thenReturn(List.of(pago));

        List<PagoResponse> historial = compraService.obtenerHistorial(CLIENTE_ID);

        assertThat(historial).singleElement().satisfies(p -> {
            assertThat(p.getId()).isEqualTo(5);
            assertThat(p.getNombreServicio()).isEqualTo("Telcel");
            assertThat(p.getEstado()).isEqualTo("EXITOSO");
            assertThat(p.getReferencia()).isEqualTo("REF1");
            assertThat(p.getIdTransaccion()).isEqualTo("999");
            assertThat(p.getLogoUrl()).isEqualTo("https://imagenes.test/servicios/133.png");
        });
    }

    @Test
    void obtenerPago_deOtroClienteONoExistente_lanzaError404() {
        when(pagoRepository.findByIdAndClienteId(5, CLIENTE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> compraService.obtenerPago(5, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
    }

    @Test
    void obtenerPago_propio_regresaElDetalle() {
        Pago pago = new Pago();
        pago.setId(5);
        pago.setEstado("PENDIENTE");
        when(pagoRepository.findByIdAndClienteId(5, CLIENTE_ID)).thenReturn(Optional.of(pago));

        assertThat(compraService.obtenerPago(5, CLIENTE_ID).getEstado()).isEqualTo("PENDIENTE");
    }

    @Test
    void obtenerPago_deServicio_incluyeCuentaEnmascaradaTitularYConcepto() {
        Pago pago = new Pago();
        pago.setId(6);
        pago.setCuentaId(CUENTA_ID);
        pago.setEstado("RECHAZADO");
        pago.setNombreServicio("CFE");
        pago.setReferencia("012345678901");
        pago.setMonto(new BigDecimal("350.00"));
        pago.setNumeroAutorizacion("-1");
        when(pagoRepository.findByIdAndClienteId(6, CLIENTE_ID)).thenReturn(Optional.of(pago));
        when(cuentaRepository.findById(CUENTA_ID)).thenReturn(Optional.of(cuentaDe(clienteActivo())));

        PagoResponse detalle = compraService.obtenerPago(6, CLIENTE_ID);

        assertThat(detalle.getConcepto()).isEqualTo("Pago de servicio CFE");
        assertThat(detalle.getCuenta()).isEqualTo("****7890");
        assertThat(detalle.getCliente()).isEqualTo("Ana Lopez Diaz");
        assertThat(detalle.getNumeroAutorizacion()).isEqualTo("-1");
    }

    // ---------- verificarReferencia ----------

    private GestoPagoProducto servicioConConsulta() {
        GestoPagoProducto servicio = productoRecargaDe10Pesos();
        servicio.setIdProducto(272);
        servicio.setIdServicio(108);
        servicio.setTipoFront(2);
        GestoPagoProducto consulta = new GestoPagoProducto();
        consulta.setIdProducto(398);
        consulta.setIdServicio(108);
        consulta.setTipoFront(4);
        when(productoRepository.findByIdProducto(272)).thenReturn(Optional.of(servicio));
        when(productoRepository.findFirstByIdServicioAndTipoFront(108, 4)).thenReturn(Optional.of(consulta));
        when(cipher.encriptar(anyString())).thenReturn("cifrado");
        return servicio;
    }

    private VerificarReferenciaRequest verificar(Integer idProducto, String referencia) {
        VerificarReferenciaRequest request = new VerificarReferenciaRequest();
        request.setIdProducto(idProducto);
        request.setReferencia(referencia);
        return request;
    }

    private GestoPagoSenTxResponse respuestaVerificacion(String codigo, String texto, String saldo) {
        GestoPagoSenTxResponse respuesta = respuestaGestoPago(codigo, texto);
        respuesta.getMensaje().setSaldo(saldo);
        return respuesta;
    }

    @Test
    void verificarReferencia_valida_regresaElAdeudoYConsultaConElProductoDeConsulta() {
        servicioConConsulta();
        when(senTxClient.verifyReference(any())).thenReturn(respuestaVerificacion("01", "Referencia Valida", "1034.5"));

        ReferenciaVerificadaResponse resultado = compraService.verificarReferencia(verificar(272, "5610440665"));

        assertThat(resultado.getEstado()).isEqualTo("VALIDA");
        assertThat(resultado.getMensaje()).isEqualTo("Referencia Valida");
        assertThat(resultado.getSaldoPendiente()).isEqualByComparingTo("1034.5");
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(cipher).encriptar(payload.capture());
        assertThat(payload.getValue())
                .isEqualTo("{\"idProducto\":398,\"idServicio\":108,\"referencia\":\"5610440665\"}");
    }

    @Test
    void verificarReferencia_validaSinSaldoLegible_regresaSaldoNull() {
        servicioConConsulta();
        when(senTxClient.verifyReference(any())).thenReturn(respuestaVerificacion("01", null, "no-es-numero"));

        ReferenciaVerificadaResponse resultado = compraService.verificarReferencia(verificar(272, "5610440665"));

        assertThat(resultado.getEstado()).isEqualTo("VALIDA");
        assertThat(resultado.getMensaje()).isEqualTo("Referencia valida");
        assertThat(resultado.getSaldoPendiente()).isNull();
    }

    @Test
    void verificarReferencia_rechazadaPorGestoPago_regresaInvalidaConSuMensaje() {
        servicioConConsulta();
        when(senTxClient.verifyReference(any())).thenReturn(respuestaVerificacion("02", "Referencia Invalida", null));

        ReferenciaVerificadaResponse resultado = compraService.verificarReferencia(verificar(272, "000"));

        assertThat(resultado.getEstado()).isEqualTo("INVALIDA");
        assertThat(resultado.getMensaje()).isEqualTo("Referencia Invalida");
        assertThat(resultado.getSaldoPendiente()).isNull();
    }

    @Test
    void verificarReferencia_respuestaSinMensaje_seTrataComoInvalida() {
        servicioConConsulta();
        when(senTxClient.verifyReference(any())).thenReturn(new GestoPagoSenTxResponse());

        ReferenciaVerificadaResponse resultado = compraService.verificarReferencia(verificar(272, "000"));

        assertThat(resultado.getEstado()).isEqualTo("INVALIDA");
        assertThat(resultado.getMensaje()).isEqualTo("GestoPago no reconocio la referencia");
    }

    @Test
    void verificarReferencia_servicioSinConsultaEnLinea_regresaNoVerificableSinLlamarAGestoPago() {
        GestoPagoProducto servicio = productoRecargaDe10Pesos();
        servicio.setTipoFront(2);
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(servicio));
        when(productoRepository.findFirstByIdServicioAndTipoFront(133, 4)).thenReturn(Optional.empty());

        ReferenciaVerificadaResponse resultado = compraService.verificarReferencia(verificar(582, "ABC123"));

        assertThat(resultado.getEstado()).isEqualTo("NO_VERIFICABLE");
        verify(senTxClient, never()).verifyReference(any());
    }

    @Test
    void verificarReferencia_productoQueNoEsPagoDeServicio_lanzaError400() {
        when(productoRepository.findByIdProducto(582)).thenReturn(Optional.of(productoRecargaDe10Pesos()));
        VerificarReferenciaRequest request = verificar(582, "ABC123");

        assertThatThrownBy(() -> compraService.verificarReferencia(request))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
    }

    @Test
    void verificarReferencia_productoNoExiste_lanzaError404() {
        when(productoRepository.findByIdProducto(1)).thenReturn(Optional.empty());
        VerificarReferenciaRequest request = verificar(1, "ABC123");

        assertThatThrownBy(() -> compraService.verificarReferencia(request))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
    }

    private CompraRequest requestPagoDeServicio() {
        CompraRequest request = requestRecarga(new BigDecimal("357.40"));
        request.setIdProducto(272);
        request.setTelefono(null);
        request.setReferencia("5610440665");
        return request;
    }

    @Test
    void iniciarCompra_referenciaQueGestoPagoNoValida_lanzaError400YNoMandaPin() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        servicioConConsulta();
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID)).thenReturn(Optional.of(saldoDe("1000.00")));
        when(senTxClient.verifyReference(any())).thenReturn(respuestaVerificacion("02", "Referencia Invalida", null));
        CompraRequest request = requestPagoDeServicio();

        assertThatThrownBy(() -> compraService.iniciarCompra(request, CLIENTE_ID))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("Referencia Invalida");
        verify(redisTemplate).delete("compra:cuenta-activa:" + CUENTA_ID);
    }

    @Test
    void iniciarCompra_referenciaValidadaPorGestoPago_continuaYMandaPin() {
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        servicioConConsulta();
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID)).thenReturn(Optional.of(saldoDe("1000.00")));
        when(senTxClient.verifyReference(any())).thenReturn(respuestaVerificacion("01", "Referencia Valida", "357.4"));

        CompraIniciadaResponse resultado = compraService.iniciarCompra(requestPagoDeServicio(), CLIENTE_ID);

        assertThat(resultado.getOperacionId()).isNotBlank();
    }

    @Test
    void iniciarCompra_conValidacionDeReferenciaDesactivada_noConsultaAGestoPago() {
        ReflectionTestUtils.setField(compraService, "exigirValidacionDeReferencia", false);
        GestoPagoProducto servicio = productoRecargaDe10Pesos();
        servicio.setTipoFront(2);
        when(cuentaRepository.findByNumeroCuenta("1234567890")).thenReturn(Optional.of(cuentaDe(clienteActivo())));
        reservaDeCuentaDisponible();
        when(productoRepository.findByIdProducto(272)).thenReturn(Optional.of(servicio));
        when(saldoRepository.findFirstByCuentaIdOrderByIdDesc(CUENTA_ID)).thenReturn(Optional.of(saldoDe("1000.00")));

        compraService.iniciarCompra(requestPagoDeServicio(), CLIENTE_ID);

        verify(productoRepository, never()).findFirstByIdServicioAndTipoFront(any(), any());
        verify(senTxClient, never()).verifyReference(any());
    }
}
