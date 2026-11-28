package com.proyecto.servicios.client;

import com.proyecto.servicios.service.FuenteCodigosPostales;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Descarga el Catalogo Nacional de Codigos Postales desde la pagina oficial
 * de Correos de Mexico. La pagina es un formulario ASP.NET: primero se pide
 * (GET) para obtener sus campos ocultos (__VIEWSTATE y compania) y despues
 * se envia (POST) eligiendo "todos los estados" y formato "txt", igual que
 * si se diera clic en "Descargar". La respuesta es un ZIP con CPdescarga.txt.
 */
@Component
@Slf4j
public class SepomexClient implements FuenteCodigosPostales {

    private static final Pattern CAMPO_OCULTO =
            Pattern.compile("id=\"(__VIEWSTATE|__VIEWSTATEGENERATOR|__EVENTVALIDATION)\" value=\"([^\"]*)\"");
    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(90);
    private static final String AGENTE = "GestoPago/1.0";

    private final URI url;
    private final HttpClient http;

    public SepomexClient(@Value("${sepomex.url}") String url) {
        this.url = URI.create(url);
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public byte[] descargarZip() throws IOException {
        String pagina = enviar(HttpRequest.newBuilder(url)
                .timeout(TIEMPO_MAXIMO)
                .header("User-Agent", AGENTE)
                .GET()
                .build(), HttpResponse.BodyHandlers.ofString()).body();

        Map<String, String> campos = new LinkedHashMap<>();
        Matcher campo = CAMPO_OCULTO.matcher(pagina);
        while (campo.find()) {
            campos.put(campo.group(1), campo.group(2));
        }
        if (!campos.containsKey("__VIEWSTATE")) {
            throw new IOException("La pagina de Correos de Mexico no trae el formulario de descarga esperado");
        }
        campos.put("cboEdo", "00");
        campos.put("rblTipo", "txt");
        campos.put("btnDescarga.x", "10");
        campos.put("btnDescarga.y", "10");

        HttpResponse<byte[]> respuesta = enviar(HttpRequest.newBuilder(url)
                .timeout(TIEMPO_MAXIMO)
                .header("User-Agent", AGENTE)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formulario(campos)))
                .build(), HttpResponse.BodyHandlers.ofByteArray());

        byte[] zip = respuesta.body();
        if (respuesta.statusCode() != 200 || zip.length < 4 || zip[0] != 'P' || zip[1] != 'K') {
            throw new IOException("Correos de Mexico no regreso el ZIP del catalogo (HTTP "
                    + respuesta.statusCode() + ", " + zip.length + " bytes)");
        }
        log.info("Catalogo de codigos postales descargado de Correos de Mexico ({} bytes)", zip.length);
        return zip;
    }

    private <T> HttpResponse<T> enviar(HttpRequest peticion, HttpResponse.BodyHandler<T> manejador) throws IOException {
        try {
            HttpResponse<T> respuesta = http.send(peticion, manejador);
            if (respuesta.statusCode() >= 400) {
                throw new IOException("Correos de Mexico respondio HTTP " + respuesta.statusCode());
            }
            return respuesta;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Se interrumpio la descarga del catalogo de codigos postales", e);
        }
    }

    private static String formulario(Map<String, String> campos) {
        return campos.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
