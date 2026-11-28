package com.proyecto.servicios.client;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contra un servidor HTTP local que imita el formulario de Correos de Mexico. */
class SepomexClientTest {

    private static final String PAGINA = """
            <form name="Form1" method="post" action="CodigoPostal_Exportar.aspx" id="Form1">
            <input type="hidden" name="__VIEWSTATE" id="__VIEWSTATE" value="/wEPDw+abc=" />
            <input type="hidden" name="__VIEWSTATEGENERATOR" id="__VIEWSTATEGENERATOR" value="BE1A6D2E" />
            <input type="hidden" name="__EVENTVALIDATION" id="__EVENTVALIDATION" value="/wEWJw==" />
            </form>
            """;

    private HttpServer servidor;
    private final AtomicReference<String> pagina = new AtomicReference<>(PAGINA);
    private final AtomicReference<byte[]> respuestaPost = new AtomicReference<>(new byte[]{'P', 'K', 3, 4, 0});
    private final AtomicReference<Integer> estadoPost = new AtomicReference<>(200);
    private final AtomicReference<String> formularioRecibido = new AtomicReference<>();

    @BeforeEach
    void levantarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/ConsultaCP/CodigoPostal_Exportar.aspx", this::atender);
        servidor.start();
    }

    @AfterEach
    void apagarServidor() {
        servidor.stop(0);
    }

    private void atender(HttpExchange intercambio) throws IOException {
        byte[] cuerpo;
        int estado = 200;
        if ("GET".equals(intercambio.getRequestMethod())) {
            cuerpo = pagina.get().getBytes(StandardCharsets.UTF_8);
        } else {
            formularioRecibido.set(URLDecoder.decode(
                    new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                    StandardCharsets.UTF_8));
            cuerpo = respuestaPost.get();
            estado = estadoPost.get();
        }
        intercambio.sendResponseHeaders(estado, cuerpo.length);
        try (OutputStream salida = intercambio.getResponseBody()) {
            salida.write(cuerpo);
        }
    }

    private SepomexClient cliente() {
        return new SepomexClient("http://127.0.0.1:" + servidor.getAddress().getPort()
                + "/ConsultaCP/CodigoPostal_Exportar.aspx");
    }

    @Test
    void descargarZip_mandaLosCamposOcultosYPideTodosLosEstadosEnTxt() throws IOException {
        byte[] zip = cliente().descargarZip();

        assertThat(zip).startsWith('P', 'K');
        assertThat(formularioRecibido.get())
                .contains("__VIEWSTATE=/wEPDw+abc=")
                .contains("__VIEWSTATEGENERATOR=BE1A6D2E")
                .contains("__EVENTVALIDATION=/wEWJw==")
                .contains("cboEdo=00")
                .contains("rblTipo=txt")
                .contains("btnDescarga.x=10");
    }

    @Test
    void descargarZip_siLaPaginaCambioYNoTraeElFormulario_falla() {
        pagina.set("<html>Sitio en mantenimiento</html>");

        assertThatThrownBy(() -> cliente().descargarZip())
                .isInstanceOf(IOException.class)
                .hasMessageContaining("formulario");
    }

    @Test
    void descargarZip_siNoRegresaUnZip_falla() {
        respuestaPost.set("<html>error</html>".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> cliente().descargarZip())
                .isInstanceOf(IOException.class)
                .hasMessageContaining("no regreso el ZIP");
    }

    @Test
    void descargarZip_conErrorDelServidor_falla() {
        estadoPost.set(500);

        assertThatThrownBy(() -> cliente().descargarZip())
                .isInstanceOf(IOException.class)
                .hasMessageContaining("HTTP 500");
    }
}
