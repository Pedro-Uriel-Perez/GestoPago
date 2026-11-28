package com.proyecto.servicios.security;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * Codigos de un solo uso basados en tiempo (TOTP, RFC 6238), los mismos que
 * genera Google Authenticator: HMAC-SHA1 del numero de periodo de 30
 * segundos, truncado a 6 digitos. El secreto se comparte con la app una vez
 * (codigo QR) y se intercambia en Base32 (RFC 4648), que es lo que esperan
 * las apps de autenticacion.
 */
@Component
public class Totp {

    static final int DIGITOS = 6;
    static final long SEGUNDOS_POR_PERIODO = 30;
    private static final int BYTES_SECRETO = 20;
    private static final String EMISOR = "GestoPago";
    private static final String ALFABETO_BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private final Clock reloj;
    private final SecureRandom aleatorio = new SecureRandom();

    public Totp() {
        this(Clock.systemUTC());
    }

    Totp(Clock reloj) {
        this.reloj = reloj;
    }

    /** Secreto nuevo de 160 bits en Base32 (32 caracteres). */
    public String generarSecreto() {
        byte[] bytes = new byte[BYTES_SECRETO];
        aleatorio.nextBytes(bytes);
        return base32(bytes);
    }

    /** El periodo de 30 segundos en curso. */
    public long periodoActual() {
        return reloj.instant().getEpochSecond() / SEGUNDOS_POR_PERIODO;
    }

    /** El codigo de 6 digitos de un periodo. */
    public String codigo(String secreto, long periodo) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA1");
            hmac.init(new SecretKeySpec(deBase32(secreto), "HmacSHA1"));
            byte[] hash = hmac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(periodo).array());
            int desplazamiento = hash[hash.length - 1] & 0x0F;
            int numero = ByteBuffer.wrap(hash, desplazamiento, Integer.BYTES).getInt() & 0x7FFFFFFF;
            return String.format("%06d", numero % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular el codigo de verificacion", e);
        }
    }

    /**
     * Revisa el codigo contra el periodo actual y uno antes y uno despues
     * (por si el reloj del telefono va un poco desfasado). Un periodo que ya
     * se uso ({@code ultimoPeriodoUsado}) o uno anterior no se acepta, para
     * que el mismo codigo no sirva dos veces. Regresa el periodo que
     * coincidio.
     */
    public OptionalLong verificar(String secreto, String codigoRecibido, Long ultimoPeriodoUsado) {
        if (secreto == null || codigoRecibido == null || !codigoRecibido.matches("\\d{" + DIGITOS + "}")) {
            return OptionalLong.empty();
        }
        long actual = periodoActual();
        for (long periodo = actual - 1; periodo <= actual + 1; periodo++) {
            boolean yaUsado = ultimoPeriodoUsado != null && periodo <= ultimoPeriodoUsado;
            if (!yaUsado && MessageDigest.isEqual(
                    codigo(secreto, periodo).getBytes(StandardCharsets.US_ASCII),
                    codigoRecibido.getBytes(StandardCharsets.US_ASCII))) {
                return OptionalLong.of(periodo);
            }
        }
        return OptionalLong.empty();
    }

    /** Lo que se mete en el QR: otpauth://totp/GestoPago:correo?secret=...&issuer=GestoPago */
    public String uri(String cuenta, String secreto) {
        String etiqueta = URLEncoder.encode(EMISOR + ":" + cuenta, StandardCharsets.UTF_8).replace("+", "%20");
        return "otpauth://totp/" + etiqueta + "?secret=" + secreto + "&issuer=" + EMISOR
                + "&algorithm=SHA1&digits=" + DIGITOS + "&period=" + SEGUNDOS_POR_PERIODO;
    }

    static String base32(byte[] datos) {
        StringBuilder texto = new StringBuilder();
        int bufer = 0;
        int bits = 0;
        for (byte b : datos) {
            bufer = (bufer << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                texto.append(ALFABETO_BASE32.charAt((bufer >> (bits - 5)) & 0x1F));
                bits -= 5;
            }
        }
        if (bits > 0) {
            texto.append(ALFABETO_BASE32.charAt((bufer << (5 - bits)) & 0x1F));
        }
        return texto.toString();
    }

    static byte[] deBase32(String texto) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int bufer = 0;
        int bits = 0;
        for (char c : texto.toUpperCase(Locale.ROOT).replace("=", "").replace(" ", "").toCharArray()) {
            int valor = ALFABETO_BASE32.indexOf(c);
            if (valor < 0) {
                throw new IllegalArgumentException("Secreto Base32 invalido");
            }
            bufer = (bufer << 5) | valor;
            bits += 5;
            if (bits >= 8) {
                bytes.write((bufer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        return bytes.toByteArray();
    }
}
