package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;
import org.junit.jupiter.api.Test;

import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class VerificadorCorreoDnsTest {

    /** DNS de mentira: registros por "dominio/tipo"; los dominios no listados no existen. */
    private static final class DnsFalso implements VerificadorCorreoDns.ConsultaDns {
        private final Map<String, List<String>> registros;
        private final List<String> consultas = new ArrayList<>();

        DnsFalso(Map<String, List<String>> registros) {
            this.registros = registros;
        }

        @Override
        public List<String> registros(String dominio, String tipo) throws NamingException {
            consultas.add(dominio + "/" + tipo);
            if (dominio.equals("lento.mx")) {
                throw new NamingException("timeout");
            }
            if (registros.keySet().stream().noneMatch(k -> k.startsWith(dominio + "/"))) {
                throw new NameNotFoundException(dominio);
            }
            return registros.getOrDefault(dominio + "/" + tipo, List.of());
        }
    }

    private final DnsFalso dns = new DnsFalso(Map.of(
            "gmail.com/MX", List.of("5 gmail-smtp-in.l.google.com."),
            "example.com/MX", List.of("0 ."),
            "solo-web.mx/A", List.of("93.184.216.34"),
            "solo-ipv6.mx/AAAA", List.of("2606:2800::1"),
            "sin-correo.mx/TXT", List.of("v=spf1 -all")));

    private final VerificadorCorreoDns verificador = new VerificadorCorreoDns(true, dns);

    @Test
    void dominioConMx_esValido() {
        assertThat(verificador.verificar("ana@Gmail.com").valido()).isTrue();
    }

    @Test
    void dominioQueNoExiste_seRechaza() {
        CorreoVerificadoResponse r = verificador.verificar("ana@gmial.con");
        assertThat(r.valido()).isFalse();
        assertThat(r.mensaje()).contains("gmial.con").contains("no existe");
    }

    @Test
    void dominioConMxNulo_noRecibeCorreos() {
        CorreoVerificadoResponse r = verificador.verificar("prueba@example.com");
        assertThat(r.valido()).isFalse();
        assertThat(r.mensaje()).contains("no recibe correos");
    }

    @Test
    void sinMxPeroConDireccion_esValidoPorqueElARecibeCorreo() {
        assertThat(verificador.verificar("ana@solo-web.mx").valido()).isTrue();
        assertThat(verificador.verificar("ana@solo-ipv6.mx").valido()).isTrue();
    }

    @Test
    void dominioSinMxNiDireccion_seRechaza() {
        assertThat(verificador.verificar("ana@sin-correo.mx").valido()).isFalse();
    }

    @Test
    void formatoSinTerminacion_seRechazaSinConsultarElDns() {
        assertThat(verificador.verificar("ana@gmail").valido()).isFalse();
        assertThat(verificador.verificar(null).valido()).isFalse();
        assertThat(dns.consultas).isEmpty();
    }

    @Test
    void elResultadoSeRecuerdaPorDominio() {
        verificador.verificar("ana@gmail.com");
        verificador.verificar("luis@gmail.com");
        verificador.verificar("x@gmial.con");
        verificador.verificar("y@gmial.con");

        assertThat(dns.consultas).containsExactly("gmail.com/MX", "gmial.con/MX");
    }

    @Test
    void fallaDelDns_aceptaElCorreoYNoLoRecuerda() {
        assertThat(verificador.verificar("ana@lento.mx").valido()).isTrue();
        verificador.verificar("ana@lento.mx");

        assertThat(dns.consultas).containsExactly("lento.mx/MX", "lento.mx/MX");
    }

    @Test
    void desactivado_soloRevisaElFormato() {
        VerificadorCorreoDns apagado = new VerificadorCorreoDns(false, dns);

        assertThat(apagado.verificar("ana@gmial.con").valido()).isTrue();
        assertThat(apagado.verificar("ana@gmial").valido()).isFalse();
        assertThat(dns.consultas).isEmpty();
    }

    @Test
    void conMuchosDominiosDistintos_vaciaLoQueRecuerda() {
        VerificadorCorreoDns conMuchos = new VerificadorCorreoDns(true, (d, t) -> List.of("10 mx." + d));
        for (int i = 0; i < VerificadorCorreoDns.MAXIMO_EN_MEMORIA; i++) {
            conMuchos.verificar("a@d" + i + ".mx");
        }
        assertThat(conMuchos.dominiosRecordados()).isEqualTo(VerificadorCorreoDns.MAXIMO_EN_MEMORIA);

        conMuchos.verificar("a@uno-mas.mx");

        assertThat(conMuchos.dominiosRecordados()).isEqualTo(1);
    }

    @Test
    void esMxNulo_soloConPuntoComoServidor() {
        assertThat(VerificadorCorreoDns.esMxNulo("0 .")).isTrue();
        assertThat(VerificadorCorreoDns.esMxNulo("10 mx.gmail.com.")).isFalse();
    }
}
