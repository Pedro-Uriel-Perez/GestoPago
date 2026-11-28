package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.model.catalogos.CorreoVerificadoResponse;
import com.proyecto.servicios.service.VerificadorCorreo;
import com.proyecto.servicios.validation.PatronesValidacion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.naming.Context;
import javax.naming.NameNotFoundException;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Revisa el dominio de un correo en el DNS: si tiene registros MX (o, a
 * falta de MX, una direccion A/AAAA, que tambien recibe correo segun el
 * RFC 5321) se acepta; si el dominio no existe o declara que no recibe
 * correos ("MX nulo", RFC 7505) se rechaza. Asi "ana@gmial.con" se detecta
 * al registrarse y no hasta que el PIN de una compra nunca llega.
 *
 * Si el DNS no contesta a tiempo el correo se acepta: no se bloquea a nadie
 * por una falla de red. El resultado se recuerda por dominio para no
 * consultar gmail.com en cada registro.
 */
@Component
@Slf4j
public class VerificadorCorreoDns implements VerificadorCorreo {

    /** Consulta de un tipo de registro DNS; separada para poder probarla sin red. */
    @FunctionalInterface
    interface ConsultaDns {
        List<String> registros(String dominio, String tipo) throws NamingException;
    }

    static final int MAXIMO_EN_MEMORIA = 1000;
    private static final CorreoVerificadoResponse VALIDO = CorreoVerificadoResponse.aceptado("Correo valido");

    private final boolean activo;
    private final ConsultaDns dns;
    private final Map<String, CorreoVerificadoResponse> porDominio = new ConcurrentHashMap<>();

    @Autowired
    public VerificadorCorreoDns(@Value("${app.correo.verificar-dominio:true}") boolean activo) {
        this(activo, VerificadorCorreoDns::consultarDns);
    }

    VerificadorCorreoDns(boolean activo, ConsultaDns dns) {
        this.activo = activo;
        this.dns = dns;
    }

    @Override
    public CorreoVerificadoResponse verificar(String correo) {
        String limpio = correo == null ? "" : correo.trim();
        if (!limpio.matches(PatronesValidacion.CORREO)) {
            return CorreoVerificadoResponse.rechazado(
                    "El correo no tiene un formato valido; debe ser como nombre@dominio.com");
        }
        if (!activo) {
            return VALIDO;
        }
        String dominio = limpio.substring(limpio.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
        CorreoVerificadoResponse conocido = porDominio.get(dominio);
        if (conocido != null) {
            return conocido;
        }
        try {
            return recordar(dominio, revisarDominio(dominio));
        } catch (NameNotFoundException e) {
            return recordar(dominio,
                    rechazo(dominio, "no existe; revisa tu correo"));
        } catch (NamingException e) {
            // Falla de red/DNS: no se guarda, se vuelve a intentar la proxima vez.
            log.warn("No se pudo consultar el DNS del dominio {}; el correo se acepta sin verificar", dominio, e);
            return CorreoVerificadoResponse.aceptado("No se pudo verificar el dominio del correo");
        }
    }

    private CorreoVerificadoResponse recordar(String dominio, CorreoVerificadoResponse resultado) {
        if (porDominio.size() >= MAXIMO_EN_MEMORIA) {
            porDominio.clear();
        }
        porDominio.put(dominio, resultado);
        return resultado;
    }

    private static CorreoVerificadoResponse rechazo(String dominio, String motivo) {
        return CorreoVerificadoResponse.rechazado("El dominio " + dominio + " " + motivo);
    }

    int dominiosRecordados() {
        return porDominio.size();
    }

    private CorreoVerificadoResponse revisarDominio(String dominio) throws NamingException {
        List<String> mx = dns.registros(dominio, "MX");
        if (!mx.isEmpty()) {
            return mx.stream().allMatch(VerificadorCorreoDns::esMxNulo)
                    ? rechazo(dominio, "no recibe correos")
                    : VALIDO;
        }
        if (!dns.registros(dominio, "A").isEmpty() || !dns.registros(dominio, "AAAA").isEmpty()) {
            return VALIDO;
        }
        return rechazo(dominio, "no recibe correos");
    }

    /** "0 ." = el dominio declara que no acepta correo (RFC 7505). */
    static boolean esMxNulo(String registroMx) {
        String[] partes = registroMx.trim().split("\\s+");
        return partes.length == 2 && ".".equals(partes[1]);
    }

    private static List<String> consultarDns(String dominio, String tipo) throws NamingException {
        // InitialDirContext solo acepta Hashtable como entorno.
        Hashtable<String, String> entorno = new Hashtable<>(); // NOSONAR java:S1149
        entorno.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
        entorno.put("com.sun.jndi.dns.timeout.initial", "2000");
        entorno.put("com.sun.jndi.dns.timeout.retries", "1");
        DirContext contexto = new InitialDirContext(entorno);
        try {
            Attribute atributo = contexto.getAttributes(dominio, new String[]{tipo}).get(tipo);
            List<String> valores = new ArrayList<>();
            if (atributo != null) {
                NamingEnumeration<?> todos = atributo.getAll();
                while (todos.hasMore()) {
                    valores.add(String.valueOf(todos.next()));
                }
            }
            return valores;
        } finally {
            contexto.close();
        }
    }
}
