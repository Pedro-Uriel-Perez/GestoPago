package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.repositorys.catalogos.CodigoPostalRepository;
import com.proyecto.servicios.service.FuenteCodigosPostales;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CargaCodigosPostalesTest {

    private static final String LICENCIA = "El Catálogo Nacional de Códigos Postales, es elaborado por Correos de México";
    private static final String ENCABEZADO = "d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado|d_ciudad|d_CP|c_estado|"
            + "c_oficina|c_CP|c_tipo_asenta|c_mnpio|id_asenta_cpcons|d_zona|c_cve_ciudad";

    @Mock
    private FuenteCodigosPostales fuente;

    @Mock
    private CodigoPostalRepository repository;

    private JdbcDataSource dataSource;
    private CargaCodigosPostales carga;

    @BeforeEach
    void setUp() throws SQLException {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:cp" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE codigos_postales (id SERIAL PRIMARY KEY, codigo_postal VARCHAR(10) NOT NULL, "
                    + "asentamiento TEXT NOT NULL, tipo_asentamiento TEXT, municipio TEXT NOT NULL, "
                    + "estado TEXT NOT NULL, ciudad TEXT)");
        }
        carga = new CargaCodigosPostales(fuente, repository, dataSource);
    }

    /** Un ZIP como el de Correos de Mexico: licencia, encabezado y filas, en ISO-8859-1. */
    private static byte[] zipCon(String... filas) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("CPdescarga.txt"));
            StringBuilder texto = new StringBuilder(LICENCIA).append("\r\n").append(ENCABEZADO).append("\r\n");
            for (String fila : filas) {
                texto.append(fila).append("\r\n");
            }
            zip.write(texto.toString().getBytes(StandardCharsets.ISO_8859_1));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static String fila(String cp, String colonia, String tipo, String municipio, String estado, String ciudad) {
        return String.join("|", cp, colonia, tipo, municipio, estado, ciudad,
                cp, "11", cp, "", "09", "014", "0001", "Urbano", "01");
    }

    private int filas() throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM codigos_postales")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private String coloniaDe(String cp) throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT asentamiento, ciudad FROM codigos_postales WHERE codigo_postal = '"
                     + cp + "'")) {
            rs.next();
            return rs.getString(1) + "/" + rs.getString(2);
        }
    }

    @Test
    void cargar_insertaCadaAsentamientoYLeeLosAcentos() throws Exception {
        when(fuente.descargarZip()).thenReturn(zipCon(
                fila("01000", "San Ángel", "Colonia", "Álvaro Obregón", "Ciudad de México", "Ciudad de México"),
                fila("37800", "Centro", "Colonia", "Dolores Hidalgo", "Guanajuato", ""),
                "linea|incompleta",
                fila("37800", "", "Colonia", "Dolores Hidalgo", "Guanajuato", "")));

        assertThat(carga.cargar()).isEqualTo(2);

        assertThat(filas()).isEqualTo(2);
        assertThat(coloniaDe("01000")).isEqualTo("San Ángel/Ciudad de México");
        assertThat(coloniaDe("37800")).isEqualTo("Centro/null");
    }

    @Test
    void cargar_masDeUnLote_insertaTodo() throws Exception {
        String[] muchas = new String[CargaCodigosPostales.TAMANO_LOTE + 5];
        for (int i = 0; i < muchas.length; i++) {
            muchas[i] = fila(String.format("%05d", i), "Colonia " + i, "Colonia", "Municipio", "Estado", "");
        }
        when(fuente.descargarZip()).thenReturn(zipCon(muchas));

        assertThat(carga.cargar()).isEqualTo(muchas.length);
        assertThat(filas()).isEqualTo(muchas.length);
    }

    @Test
    void cargar_reemplazaLoQueHabia() throws Exception {
        when(fuente.descargarZip()).thenReturn(zipCon(fila("37800", "Centro", "Colonia", "M", "E", "")));
        carga.cargar();
        carga.cargar();

        assertThat(filas()).isEqualTo(1);
    }

    @Test
    void cargar_archivoSinFilas_fallaYDejaLaTablaComoEstaba() throws Exception {
        when(fuente.descargarZip())
                .thenReturn(zipCon(fila("37800", "Centro", "Colonia", "M", "E", "")))
                .thenReturn(zipCon());
        carga.cargar();

        assertThatThrownBy(() -> carga.cargar()).isInstanceOf(IOException.class).hasMessageContaining("no trae");
        assertThat(filas()).isEqualTo(1);
    }

    @Test
    void cargar_zipVacio_falla() throws Exception {
        ByteArrayOutputStream vacio = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(vacio)) {
            zip.setComment("sin archivos");
        }
        when(fuente.descargarZip()).thenReturn(vacio.toByteArray());

        assertThatThrownBy(() -> carga.cargar()).isInstanceOf(IOException.class).hasMessageContaining("vacio");
    }

    @Test
    void cargarSiEstaVacio_conCatalogoYaCargado_noDescargaNada() throws Exception {
        when(repository.count()).thenReturn(150_000L);

        carga.cargarSiEstaVacio();

        verify(fuente, never()).descargarZip();
    }

    @Test
    void cargarSiEstaVacio_tablaVacia_descargaYCarga() throws Exception {
        when(repository.count()).thenReturn(0L);
        when(fuente.descargarZip()).thenReturn(zipCon(fila("37800", "Centro", "Colonia", "M", "E", "")));

        carga.cargarSiEstaVacio();

        assertThat(filas()).isEqualTo(1);
    }

    @Test
    void cargarSiEstaVacio_siLaDescargaFalla_soloLoRegistra() throws Exception {
        when(repository.count()).thenReturn(0L);
        when(fuente.descargarZip()).thenThrow(new IOException("sin red"));

        carga.cargarSiEstaVacio();

        assertThat(filas()).isZero();
    }
}
