package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.catalogos.CodigoPostal;
import com.proyecto.servicios.entity.catalogos.Ocupacion;
import com.proyecto.servicios.entity.catalogos.RangoIngreso;
import com.proyecto.servicios.exception.NegocioException;
import com.proyecto.servicios.model.catalogos.CodigoPostalResponse;
import com.proyecto.servicios.model.clientes.DomicilioRequest;
import com.proyecto.servicios.repositorys.catalogos.CodigoPostalRepository;
import com.proyecto.servicios.repositorys.catalogos.OcupacionRepository;
import com.proyecto.servicios.repositorys.catalogos.RangoIngresoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogoServiceImplTest {

    @Mock
    private OcupacionRepository ocupacionRepository;

    @Mock
    private RangoIngresoRepository rangoIngresoRepository;

    @Mock
    private CodigoPostalRepository codigoPostalRepository;

    private CatalogoServiceImpl servicio;

    @BeforeEach
    void setUp() {
        servicio = new CatalogoServiceImpl(ocupacionRepository, rangoIngresoRepository, codigoPostalRepository);
    }

    private static CodigoPostal asentamiento(String nombre, String tipo) {
        CodigoPostal cp = new CodigoPostal();
        cp.setCodigoPostal("37800");
        cp.setAsentamiento(nombre);
        cp.setTipoAsentamiento(tipo);
        cp.setMunicipio("Dolores Hidalgo Cuna de la Independencia Nacional");
        cp.setEstado("Guanajuato");
        cp.setCiudad("Dolores Hidalgo");
        return cp;
    }

    private static DomicilioRequest domicilio(String colonia, String codigoPostal, String pais) {
        DomicilioRequest d = new DomicilioRequest();
        d.setColonia(colonia);
        d.setCodigoPostal(codigoPostal);
        d.setMunicipio("lo que escribio");
        d.setEstado("lo que escribio");
        d.setPais(pais);
        return d;
    }

    @Test
    void obtenerOcupaciones_lasRegresaEnElOrdenDelCatalogo() {
        Ocupacion o = new Ocupacion();
        o.setId(1);
        o.setNombre("Abogado(a)");
        when(ocupacionRepository.findAllByOrderByIdAsc()).thenReturn(List.of(o));

        assertThat(servicio.obtenerOcupaciones()).singleElement()
                .satisfies(r -> assertThat(r.nombre()).isEqualTo("Abogado(a)"));
    }

    @Test
    void obtenerRangosIngreso_incluyeMinimoYMaximo() {
        RangoIngreso r = new RangoIngreso();
        r.setId(10);
        r.setDescripcion("Más de $50,000");
        r.setMinimo(new BigDecimal("50000"));
        when(rangoIngresoRepository.findAllByOrderByMinimoAsc()).thenReturn(List.of(r));

        assertThat(servicio.obtenerRangosIngreso()).singleElement().satisfies(rango -> {
            assertThat(rango.minimo()).isEqualByComparingTo("50000");
            assertThat(rango.maximo()).isNull();
        });
    }

    @Test
    void buscarOcupacionYRango_inexistentes_lanzan400() {
        when(ocupacionRepository.findById(99)).thenReturn(Optional.empty());
        when(rangoIngresoRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.buscarOcupacion(99))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
        assertThatThrownBy(() -> servicio.buscarRangoIngreso(99))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
    }

    @Test
    void buscarOcupacionYRango_existentes_losRegresa() {
        Ocupacion o = new Ocupacion();
        RangoIngreso r = new RangoIngreso();
        when(ocupacionRepository.findById(1)).thenReturn(Optional.of(o));
        when(rangoIngresoRepository.findById(2)).thenReturn(Optional.of(r));

        assertThat(servicio.buscarOcupacion(1)).isSameAs(o);
        assertThat(servicio.buscarRangoIngreso(2)).isSameAs(r);
    }

    @Test
    void consultarCodigoPostal_regresaEstadoMunicipioYColoniasSinRepetir() {
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("37800")).thenReturn(List.of(
                asentamiento("Centro", "Colonia"), asentamiento("Centro", "Colonia"), asentamiento("Centro", "Barrio")));

        CodigoPostalResponse respuesta = servicio.consultarCodigoPostal("37800");

        assertThat(respuesta.estado()).isEqualTo("Guanajuato");
        assertThat(respuesta.municipio()).isEqualTo("Dolores Hidalgo Cuna de la Independencia Nacional");
        assertThat(respuesta.ciudad()).isEqualTo("Dolores Hidalgo");
        assertThat(respuesta.colonias()).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234", "12345678901", "37a00"})
    void consultarCodigoPostal_conFormatoInvalido_lanza400(String cp) {
        assertThatThrownBy(() -> servicio.consultarCodigoPostal(cp))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
        verifyNoInteractions(codigoPostalRepository);
    }

    @Test
    void consultarCodigoPostal_nulo_lanza400() {
        assertThatThrownBy(() -> servicio.consultarCodigoPostal(null))
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
    }

    @Test
    void consultarCodigoPostal_inexistente_lanza404() {
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("99999")).thenReturn(List.of());
        when(codigoPostalRepository.count()).thenReturn(150_000L);

        assertThatThrownBy(() -> servicio.consultarCodigoPostal("99999"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
    }

    @Test
    void consultarCodigoPostal_catalogoSinCargar_lanza503() {
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("37800")).thenReturn(List.of());
        when(codigoPostalRepository.count()).thenReturn(0L);

        assertThatThrownBy(() -> servicio.consultarCodigoPostal("37800"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void validarDomicilio_enMexico_tomaColoniaMunicipioYEstadoDelCatalogo() {
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("37800"))
                .thenReturn(List.of(asentamiento("San Cristóbal", "Barrio")));
        DomicilioRequest d = domicilio("  san   cristobal ", "37800", "méxico");

        servicio.validarDomicilio(d);

        assertThat(d.getColonia()).isEqualTo("San Cristóbal");
        assertThat(d.getMunicipio()).isEqualTo("Dolores Hidalgo Cuna de la Independencia Nacional");
        assertThat(d.getEstado()).isEqualTo("Guanajuato");
        assertThat(d.getPais()).isEqualTo("México");
    }

    @Test
    void validarDomicilio_coloniaQueNoEsDelCodigoPostal_lanza400() {
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("37800"))
                .thenReturn(List.of(asentamiento("Centro", "Colonia")));
        DomicilioRequest d = domicilio("Polanco", "37800", "Mexico");

        assertThatThrownBy(() -> servicio.validarDomicilio(d))
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("no pertenece");
    }

    @Test
    void validarDomicilio_codigoPostalInexistente_lanza400() {
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("00001")).thenReturn(List.of());
        when(codigoPostalRepository.count()).thenReturn(150_000L);
        DomicilioRequest d = domicilio("Centro", "00001", "MX");

        assertThatThrownBy(() -> servicio.validarDomicilio(d))
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("no existe");
    }

    @Test
    void validarDomicilio_sinCatalogoCargado_loAceptaComoVino() {
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("37800")).thenReturn(List.of());
        when(codigoPostalRepository.count()).thenReturn(0L);
        DomicilioRequest d = domicilio("Centro", "37800", "Mexico");

        servicio.validarDomicilio(d);

        assertThat(d.getMunicipio()).isEqualTo("lo que escribio");
    }

    @Test
    void validarDomicilio_deOtroPais_noSeRevisaContraElCatalogo() {
        DomicilioRequest d = domicilio("Downtown", "9021012345", "Estados Unidos");

        servicio.validarDomicilio(d);

        verify(codigoPostalRepository, never()).findByCodigoPostalOrderByAsentamientoAsc("9021012345");
        assertThat(d.getColonia()).isEqualTo("Downtown");
    }

    @Test
    void esMexico_reconoceLasFormasComunesDeEscribirlo() {
        assertThat(CatalogoServiceImpl.esMexico("México")).isTrue();
        assertThat(CatalogoServiceImpl.esMexico(" estados unidos mexicanos ")).isTrue();
        assertThat(CatalogoServiceImpl.esMexico("Guatemala")).isFalse();
        assertThat(CatalogoServiceImpl.esMexico(null)).isFalse();
    }
}
