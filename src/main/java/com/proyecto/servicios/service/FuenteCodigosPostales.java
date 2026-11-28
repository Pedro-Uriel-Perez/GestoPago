package com.proyecto.servicios.service;

import java.io.IOException;

/**
 * De donde sale el catalogo de codigos postales: el ZIP que publica Correos
 * de Mexico (SepomexClient). Separado para poder probar la carga sin
 * descargar nada.
 */
public interface FuenteCodigosPostales {

    /** El ZIP con CPdescarga.txt (formato "txt" de Correos de Mexico). */
    byte[] descargarZip() throws IOException;
}
