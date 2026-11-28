package com.proyecto.servicios.repositorys.catalogos;

import com.proyecto.servicios.entity.catalogos.Ocupacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OcupacionRepository extends JpaRepository<Ocupacion, Integer> {

    /** En el orden en que se insertaron (alfabetico, "Otra" al final). */
    List<Ocupacion> findAllByOrderByIdAsc();
}
