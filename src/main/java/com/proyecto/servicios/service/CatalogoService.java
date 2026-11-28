package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.catalogos.Ocupacion;
import com.proyecto.servicios.entity.catalogos.RangoIngreso;
import com.proyecto.servicios.model.catalogos.CodigoPostalResponse;
import com.proyecto.servicios.model.catalogos.OcupacionResponse;
import com.proyecto.servicios.model.catalogos.RangoIngresoResponse;
import com.proyecto.servicios.model.clientes.DomicilioRequest;

import java.util.List;

/** Catalogos del registro de clientes: ocupaciones, rangos de ingreso y codigos postales. */
public interface CatalogoService {

    List<OcupacionResponse> obtenerOcupaciones();

    List<RangoIngresoResponse> obtenerRangosIngreso();

    /** Lanza NegocioException (400) si el id no esta en el catalogo. */
    Ocupacion buscarOcupacion(Integer id);

    /** Lanza NegocioException (400) si el id no esta en el catalogo. */
    RangoIngreso buscarRangoIngreso(Integer id);

    /**
     * Estado, municipio y colonias del codigo postal. 404 si no existe en el
     * catalogo, 503 si el catalogo todavia no se ha cargado.
     */
    CodigoPostalResponse consultarCodigoPostal(String codigoPostal);

    /**
     * Para domicilios en Mexico: exige que el codigo postal exista y que la
     * colonia sea una de las suyas, y deja colonia, municipio y estado
     * escritos exactamente como en el catalogo. Domicilios de otro pais no
     * se revisan contra el catalogo.
     */
    void validarDomicilio(DomicilioRequest domicilio);
}
