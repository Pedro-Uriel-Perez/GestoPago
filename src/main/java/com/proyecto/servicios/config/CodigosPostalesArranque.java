package com.proyecto.servicios.config;

import com.proyecto.servicios.service.Impl.CargaCodigosPostales;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * El catalogo de codigos postales no viene en el repositorio: la licencia de
 * Correos de Mexico permite usarlo pero no redistribuirlo. Por eso, al
 * arrancar con la tabla vacia (base de datos nueva) la app lo descarga ella
 * misma de la pagina oficial. Una vez cargado no se vuelve a descargar.
 *
 * sepomex.carga-al-arrancar=false lo apaga (perfil de pruebas).
 */
@Component
public class CodigosPostalesArranque implements ApplicationRunner {

    private final CargaCodigosPostales carga;
    private final boolean activo;

    public CodigosPostalesArranque(CargaCodigosPostales carga,
                                   @Value("${sepomex.carga-al-arrancar:true}") boolean activo) {
        this.carga = carga;
        this.activo = activo;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (activo) {
            carga.cargarSiEstaVacio();
        }
    }
}
