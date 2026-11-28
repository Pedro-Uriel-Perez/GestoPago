package com.proyecto.servicios.repositorys.catalogos;

import com.proyecto.servicios.entity.catalogos.RangoIngreso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RangoIngresoRepository extends JpaRepository<RangoIngreso, Integer> {

    List<RangoIngreso> findAllByOrderByMinimoAsc();
}
