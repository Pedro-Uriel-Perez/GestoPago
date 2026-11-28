package com.proyecto.servicios.config;

import com.proyecto.servicios.service.Impl.CargaCodigosPostales;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class CodigosPostalesArranqueTest {

    private final CargaCodigosPostales carga = mock(CargaCodigosPostales.class);

    @Test
    void alArrancar_pideCargarElCatalogoSiHaceFalta() {
        new CodigosPostalesArranque(carga, true).run(null);

        verify(carga).cargarSiEstaVacio();
    }

    @Test
    void apagado_noHaceNada() {
        new CodigosPostalesArranque(carga, false).run(null);

        verify(carga, never()).cargarSiEstaVacio();
    }
}
