package com.proyecto.servicios.service.Impl;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import com.proyecto.servicios.model.compras.PagoResponse;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MailServiceImplTest {

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private MailServiceImpl mailService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(mailService, "remitente", "remitente@correo.com");
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    private MimeMessage mensajeEnviado() {
        ArgumentCaptor<MimeMessage> mensaje = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(mensaje.capture());
        return mensaje.getValue();
    }

    /** Las partes de texto del correo: [texto plano, html]. */
    private static List<String> partesDeTexto(MimeMessage mensaje) throws Exception {
        List<String> partes = new ArrayList<>();
        recolectar(mensaje.getContent(), partes);
        return partes;
    }

    private static void recolectar(Object contenido, List<String> partes) throws Exception {
        if (contenido instanceof Multipart multiparte) {
            for (int i = 0; i < multiparte.getCount(); i++) {
                BodyPart parte = multiparte.getBodyPart(i);
                recolectar(parte.getContent(), partes);
            }
        } else if (contenido instanceof String texto) {
            partes.add(texto);
        }
    }

    @Test
    void enviarCodigoVerificacion_mandaElPinEnHtmlYTextoPlanoDesdeGestoPago() throws Exception {
        mailService.enviarCodigoVerificacion("cliente@correo.com", "123456");

        MimeMessage mensaje = mensajeEnviado();
        InternetAddress de = (InternetAddress) mensaje.getFrom()[0];
        assertThat(de.getAddress()).isEqualTo("remitente@correo.com");
        assertThat(de.getPersonal()).isEqualTo("GestoPago");
        assertThat(((InternetAddress) mensaje.getAllRecipients()[0]).getAddress()).isEqualTo("cliente@correo.com");
        assertThat(mensaje.getSubject()).isEqualTo("Codigo de verificacion GestoPago");

        List<String> partes = partesDeTexto(mensaje);
        assertThat(partes).hasSize(2);
        assertThat(partes.get(0)).contains("123456").contains("5 minutos").doesNotContain("<");
        assertThat(partes.get(1)).contains("<html").contains("123456").contains("Confirma tu pago");
    }

    @Test
    void enviarAlertaInicioSesion_avisaDesdeQueDispositivoYCuando() throws Exception {
        mailService.enviarAlertaInicioSesion("cliente@correo.com", "MOVIL", LocalDateTime.of(2026, 11, 13, 10, 42));

        MimeMessage mensaje = mensajeEnviado();
        assertThat(mensaje.getSubject()).isEqualTo("Nuevo inicio de sesion en tu cuenta GestoPago");
        List<String> partes = partesDeTexto(mensaje);
        assertThat(partes.get(0)).contains("la aplicacion movil").contains("13/11/2026 a las 10:42");
        assertThat(partes.get(1)).contains("La aplicación móvil").contains("13/11/2026 a las 10:42");
    }

    @Test
    void enviarAlertaInicioSesion_desdeWeb_mencionaLaPlataformaWeb() throws Exception {
        mailService.enviarAlertaInicioSesion("cliente@correo.com", "WEB", LocalDateTime.of(2026, 11, 13, 10, 42));

        List<String> partes = partesDeTexto(mensajeEnviado());
        assertThat(partes.get(0)).contains("la plataforma web");
        assertThat(partes.get(1)).contains("La plataforma web");
    }

    private static PagoResponse comprobante(String estado) {
        PagoResponse c = new PagoResponse();
        c.setId(77);
        c.setEstado(estado);
        c.setConcepto("Recarga de $10.00 Telcel");
        c.setMonto(new BigDecimal("10.00"));
        c.setTelefono("5555555551");
        c.setNumeroAutorizacion("-1");
        c.setCodigoRespuesta("55");
        c.setMensaje("Origen Valido");
        c.setUpc("2ea0b9b14234432");
        c.setHoraLocal("20261120183503");
        c.setDispositivo("GPS83-TPV-17");
        c.setUnidad("083");
        c.setFecha(LocalDateTime.of(2026, 11, 20, 18, 35));
        c.setCuenta("****1804");
        c.setCliente("Ana Lopez Diaz");
        c.setLeyenda("Dudas al *264 <Telcel> & conserva tu comprobante");
        return c;
    }

    @Test
    void enviarComprobante_rechazado_incluyeLosDatosDelTicketYEscapaElHtml() throws Exception {
        mailService.enviarComprobante("cliente@correo.com", comprobante("RECHAZADO"));

        MimeMessage mensaje = mensajeEnviado();
        assertThat(mensaje.getSubject()).isEqualTo("Comprobante de pago GestoPago - Rechazado");
        List<String> partes = partesDeTexto(mensaje);
        assertThat(partes.get(0))
                .contains("Recarga de $10.00 Telcel")
                .contains("Número de autorización: -1")
                .contains("UPC: 2ea0b9b14234432")
                .contains("Hora local enviada: 20261120183503")
                .contains("Dispositivo: GPS83-TPV-17")
                .contains("Respuesta GestoPago: 55 - Origen Valido")
                .contains("Cuenta: ****1804")
                .doesNotContain("Folio GestoPago");
        assertThat(partes.get(1))
                .contains("#F87171")
                .contains("$10.00")
                .contains("&lt;Telcel&gt; &amp; conserva")
                .doesNotContain("<Telcel>");
    }

    @Test
    void enviarComprobante_exitosoYPendiente_cambianElEstado() throws Exception {
        PagoResponse exitoso = comprobante("EXITOSO");
        exitoso.setLeyenda(null);
        exitoso.setCodigoRespuesta(null);
        // Un mensaje nuevo por envio: el de setUp siempre regresa el mismo.
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        mailService.enviarComprobante("cliente@correo.com", exitoso);
        mailService.enviarComprobante("cliente@correo.com", comprobante("PENDIENTE"));

        ArgumentCaptor<MimeMessage> enviados = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(enviados.capture());
        assertThat(enviados.getAllValues().get(0).getSubject()).endsWith("Exitoso");
        assertThat(partesDeTexto(enviados.getAllValues().get(0)).get(1)).contains("#C8F25A");
        assertThat(enviados.getAllValues().get(1).getSubject()).endsWith("Pendiente de confirmar");
    }
}
