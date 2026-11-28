package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.catalogos.CodigoPostal;
import com.proyecto.servicios.entity.catalogos.Ocupacion;
import com.proyecto.servicios.entity.catalogos.RangoIngreso;
import com.proyecto.servicios.exception.NegocioException;
import com.proyecto.servicios.model.catalogos.CodigoPostalResponse;
import com.proyecto.servicios.model.catalogos.ColoniaResponse;
import com.proyecto.servicios.model.catalogos.OcupacionResponse;
import com.proyecto.servicios.model.catalogos.RangoIngresoResponse;
import com.proyecto.servicios.model.clientes.DomicilioRequest;
import com.proyecto.servicios.repositorys.catalogos.CodigoPostalRepository;
import com.proyecto.servicios.repositorys.catalogos.OcupacionRepository;
import com.proyecto.servicios.repositorys.catalogos.RangoIngresoRepository;
import com.proyecto.servicios.service.CatalogoService;
import com.proyecto.servicios.validation.PatronesValidacion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@Slf4j
public class CatalogoServiceImpl implements CatalogoService {

    /** Como puede venir escrito el pais de un domicilio en Mexico (ya sin acentos). */
    private static final Set<String> NOMBRES_MEXICO = Set.of("MEXICO", "ESTADOS UNIDOS MEXICANOS", "MX");
    static final String PAIS_MEXICO = "México";

    private final OcupacionRepository ocupacionRepository;
    private final RangoIngresoRepository rangoIngresoRepository;
    private final CodigoPostalRepository codigoPostalRepository;

    public CatalogoServiceImpl(OcupacionRepository ocupacionRepository,
                               RangoIngresoRepository rangoIngresoRepository,
                               CodigoPostalRepository codigoPostalRepository) {
        this.ocupacionRepository = ocupacionRepository;
        this.rangoIngresoRepository = rangoIngresoRepository;
        this.codigoPostalRepository = codigoPostalRepository;
    }

    @Override
    public List<OcupacionResponse> obtenerOcupaciones() {
        return ocupacionRepository.findAllByOrderByIdAsc().stream()
                .map(o -> new OcupacionResponse(o.getId(), o.getNombre()))
                .toList();
    }

    @Override
    public List<RangoIngresoResponse> obtenerRangosIngreso() {
        return rangoIngresoRepository.findAllByOrderByMinimoAsc().stream()
                .map(r -> new RangoIngresoResponse(r.getId(), r.getDescripcion(), r.getMinimo(), r.getMaximo()))
                .toList();
    }

    @Override
    public Ocupacion buscarOcupacion(Integer id) {
        return ocupacionRepository.findById(id)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST,
                        "La ocupacion con id " + id + " no existe en el catalogo"));
    }

    @Override
    public RangoIngreso buscarRangoIngreso(Integer id) {
        return rangoIngresoRepository.findById(id)
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST,
                        "El rango de ingreso con id " + id + " no existe en el catalogo"));
    }

    @Override
    public CodigoPostalResponse consultarCodigoPostal(String codigoPostal) {
        if (codigoPostal == null || !codigoPostal.matches(PatronesValidacion.CODIGO_POSTAL)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El codigo postal debe tener de 5 a 10 digitos");
        }
        List<CodigoPostal> asentamientos = codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc(codigoPostal);
        if (asentamientos.isEmpty()) {
            if (codigoPostalRepository.count() == 0) {
                throw new NegocioException(HttpStatus.SERVICE_UNAVAILABLE,
                        "El catalogo de codigos postales todavia se esta cargando, intenta de nuevo en un minuto");
            }
            throw new NegocioException(HttpStatus.NOT_FOUND,
                    "El codigo postal " + codigoPostal + " no existe en el catalogo de Correos de Mexico");
        }
        CodigoPostal primero = asentamientos.get(0);
        List<ColoniaResponse> colonias = asentamientos.stream()
                .map(a -> new ColoniaResponse(a.getAsentamiento(), a.getTipoAsentamiento()))
                .distinct()
                .toList();
        return new CodigoPostalResponse(codigoPostal, primero.getEstado(), primero.getMunicipio(),
                primero.getCiudad(), colonias);
    }

    @Override
    public void validarDomicilio(DomicilioRequest domicilio) {
        if (!esMexico(domicilio.getPais())) {
            return;
        }
        List<CodigoPostal> asentamientos = codigoPostalRepository
                .findByCodigoPostalOrderByAsentamientoAsc(domicilio.getCodigoPostal());
        if (asentamientos.isEmpty()) {
            if (codigoPostalRepository.count() == 0) {
                // Sin catalogo (aun no termina de descargarse, o Correos de
                // Mexico no respondio) no se bloquea el registro.
                log.warn("Catalogo de codigos postales vacio: el domicilio se acepta sin validar. cp={}",
                        domicilio.getCodigoPostal());
                return;
            }
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El codigo postal " + domicilio.getCodigoPostal()
                    + " no existe en el catalogo de Correos de Mexico");
        }
        String colonia = normalizar(domicilio.getColonia());
        CodigoPostal elegido = asentamientos.stream()
                .filter(a -> normalizar(a.getAsentamiento()).equals(colonia))
                .findFirst()
                .orElseThrow(() -> new NegocioException(HttpStatus.BAD_REQUEST, "La colonia '"
                        + domicilio.getColonia() + "' no pertenece al codigo postal " + domicilio.getCodigoPostal()));
        domicilio.setColonia(elegido.getAsentamiento());
        domicilio.setMunicipio(elegido.getMunicipio());
        domicilio.setEstado(elegido.getEstado());
        domicilio.setPais(PAIS_MEXICO);
    }

    static boolean esMexico(String pais) {
        return pais != null && NOMBRES_MEXICO.contains(normalizar(pais).toUpperCase(Locale.ROOT));
    }

    /** Sin acentos, sin espacios de sobra y en minusculas, para comparar nombres. */
    static String normalizar(String texto) {
        String sinAcentos = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinAcentos.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
