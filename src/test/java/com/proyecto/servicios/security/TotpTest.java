package com.proyecto.servicios.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TotpTest {

    /** Secreto de los vectores de prueba del RFC 6238 ("12345678901234567890"). */
    private static final String SECRETO_RFC =
            Totp.base32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    private static Totp aLas(long segundosUnix) {
        return new Totp(Clock.fixed(Instant.ofEpochSecond(segundosUnix), ZoneOffset.UTC));
    }

    @Test
    void codigo_coincideConLosVectoresDelRfc6238() {
        // El RFC da 8 digitos; Google Authenticator usa los ultimos 6.
        assertThat(aLas(59).codigo(SECRETO_RFC, 59 / 30)).isEqualTo("287082");
        assertThat(aLas(0).codigo(SECRETO_RFC, 1111111109L / 30)).isEqualTo("081804");
        assertThat(aLas(0).codigo(SECRETO_RFC, 1234567890L / 30)).isEqualTo("005924");
        assertThat(aLas(0).codigo(SECRETO_RFC, 2000000000L / 30)).isEqualTo("279037");
    }

    @Test
    void base32_vaYVieneSinPerderDatos() {
        assertThat(SECRETO_RFC).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(new String(Totp.deBase32("gezdgnbv gy3tqojq===="), StandardCharsets.US_ASCII)).isEqualTo("1234567890");
        assertThat(Totp.base32(new byte[]{(byte) 0xFF})).isEqualTo("74");
        assertThatThrownBy(() -> Totp.deBase32("1!")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void verificar_aceptaElPeriodoActualYUnoAntesODespues() {
        Totp totp = aLas(1_000_000L * 30 + 10);
        long actual = totp.periodoActual();

        assertThat(totp.verificar(SECRETO_RFC, totp.codigo(SECRETO_RFC, actual), null)).hasValue(actual);
        assertThat(totp.verificar(SECRETO_RFC, totp.codigo(SECRETO_RFC, actual - 1), null)).hasValue(actual - 1);
        assertThat(totp.verificar(SECRETO_RFC, totp.codigo(SECRETO_RFC, actual + 1), null)).hasValue(actual + 1);
        assertThat(totp.verificar(SECRETO_RFC, totp.codigo(SECRETO_RFC, actual + 2), null)).isEmpty();
    }

    @Test
    void verificar_noAceptaUnCodigoYaUsadoNiFormatosRaros() {
        Totp totp = aLas(1_000_000L * 30);
        long actual = totp.periodoActual();
        String codigo = totp.codigo(SECRETO_RFC, actual);

        assertThat(totp.verificar(SECRETO_RFC, codigo, actual)).isEmpty();
        assertThat(totp.verificar(SECRETO_RFC, "12345", null)).isEmpty();
        assertThat(totp.verificar(SECRETO_RFC, null, null)).isEmpty();
        assertThat(totp.verificar(null, codigo, null)).isEmpty();
    }

    @Test
    void generarSecreto_y_uriParaElQr() {
        Totp totp = new Totp();
        String secreto = totp.generarSecreto();

        assertThat(secreto).hasSize(32).matches("[A-Z2-7]+");
        assertThat(totp.uri("ana lopez@correo.com", secreto))
                .startsWith("otpauth://totp/GestoPago%3Aana%20lopez%40correo.com?secret=" + secreto)
                .contains("issuer=GestoPago").contains("digits=6").contains("period=30");
        assertThat(CodigoQr.comoDataUri(totp.uri("a@b.com", secreto))).startsWith("data:image/png;base64,iVBOR");
    }
}
