package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.repositorys.catalogos.CodigoPostalRepository;
import com.proyecto.servicios.service.FuenteCodigosPostales;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.zip.ZipInputStream;

/**
 * Carga en la tabla codigos_postales el catalogo de Correos de Mexico.
 *
 * El archivo (CPdescarga.txt) viene en ISO-8859-1, separado por "|": la
 * primera linea es la nota de licencia, la segunda los encabezados
 * (d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado|d_ciudad|...) y despues
 * una linea por asentamiento (~160 mil).
 *
 * La carga completa va en una sola transaccion (borrar + insertar): si algo falla a
 * la mitad no queda un catalogo incompleto, y mientras carga las consultas
 * siguen viendo la tabla como estaba.
 */
@Component
@Slf4j
public class CargaCodigosPostales {

    static final int TAMANO_LOTE = 2000;
    private static final String ENCABEZADO = "d_codigo|";
    private static final String INSERTAR = "INSERT INTO codigos_postales "
            + "(codigo_postal, asentamiento, tipo_asentamiento, municipio, estado, ciudad) VALUES (?, ?, ?, ?, ?, ?)";

    private final FuenteCodigosPostales fuente;
    private final CodigoPostalRepository repository;
    private final DataSource dataSource;

    public CargaCodigosPostales(FuenteCodigosPostales fuente,
                                CodigoPostalRepository repository,
                                @Qualifier("sfDatasource") DataSource dataSource) {
        this.fuente = fuente;
        this.repository = repository;
        this.dataSource = dataSource;
    }

    /**
     * En segundo plano para no retrasar el arranque (la descarga y la carga
     * tardan alrededor de un minuto). Si falla solo se registra: el registro
     * de clientes sigue funcionando sin validar contra el catalogo y se
     * vuelve a intentar en el siguiente arranque.
     */
    @Async
    public void cargarSiEstaVacio() {
        if (repository.count() > 0) {
            return;
        }
        try {
            log.info("Catalogo de codigos postales vacio, descargandolo de Correos de Mexico");
            int filas = cargar();
            log.info("Catalogo de codigos postales cargado: {} asentamientos", filas);
        } catch (IOException | SQLException | RuntimeException e) {
            log.error("No se pudo cargar el catalogo de codigos postales de Correos de Mexico", e);
        }
    }

    /** Reemplaza el contenido de la tabla con el ZIP de la fuente; regresa cuantas filas inserto. */
    int cargar() throws IOException, SQLException {
        byte[] zip = fuente.descargarZip();
        try (Connection conexion = dataSource.getConnection()) {
            boolean autoCommit = conexion.getAutoCommit();
            conexion.setAutoCommit(false);
            try {
                int filas = reemplazar(conexion, zip);
                conexion.commit();
                return filas;
            } catch (IOException | SQLException | RuntimeException e) {
                conexion.rollback();
                throw e;
            } finally {
                conexion.setAutoCommit(autoCommit);
            }
        }
    }

    private int reemplazar(Connection conexion, byte[] zip) throws IOException, SQLException {
        try (Statement borrar = conexion.createStatement()) {
            borrar.executeUpdate("DELETE FROM codigos_postales");
        }
        try (ZipInputStream archivo = new ZipInputStream(new ByteArrayInputStream(zip));
             PreparedStatement insertar = conexion.prepareStatement(INSERTAR)) {
            if (archivo.getNextEntry() == null) {
                throw new IOException("El ZIP de Correos de Mexico viene vacio");
            }
            BufferedReader lector = new BufferedReader(new InputStreamReader(archivo, StandardCharsets.ISO_8859_1));
            int filas = 0;
            boolean despuesDelEncabezado = false;
            String linea;
            while ((linea = lector.readLine()) != null) {
                if (!despuesDelEncabezado) {
                    despuesDelEncabezado = linea.startsWith(ENCABEZADO);
                } else if (agregar(insertar, linea.split("\\|", -1))) {
                    filas++;
                    if (filas % TAMANO_LOTE == 0) {
                        insertar.executeBatch();
                    }
                }
            }
            insertar.executeBatch();
            if (filas == 0) {
                throw new IOException("El archivo de Correos de Mexico no trae codigos postales");
            }
            return filas;
        }
    }

    private static boolean agregar(PreparedStatement insertar, String[] columnas) throws SQLException {
        if (columnas.length < 6 || columnas[0].isBlank() || columnas[1].isBlank()
                || columnas[3].isBlank() || columnas[4].isBlank()) {
            return false;
        }
        insertar.setString(1, columnas[0].trim());
        insertar.setString(2, columnas[1].trim());
        insertar.setString(3, vacioANulo(columnas[2]));
        insertar.setString(4, columnas[3].trim());
        insertar.setString(5, columnas[4].trim());
        insertar.setString(6, vacioANulo(columnas[5]));
        insertar.addBatch();
        return true;
    }

    private static String vacioANulo(String valor) {
        return valor.isBlank() ? null : valor.trim();
    }
}
