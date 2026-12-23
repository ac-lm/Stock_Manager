package com.taller.gestion.incidencias.repository;

import com.taller.gestion.incidencias.entity.EstadoIncidencia;
import com.taller.gestion.incidencias.entity.Incidencia;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Repository
public interface IncidenciaRepository
        extends JpaRepository<Incidencia, Long>, JpaSpecificationExecutor<Incidencia> {

    /**
     * Criteria en vez de JPQL con parámetros opcionales: cuando desde/hasta llegan null,
     * PostgreSQL no puede inferir el tipo del parámetro y falla con
     * "cannot cast type bytea to date/timestamp". Acá solo se agrega el predicado presente.
     */
    default Page<Incidencia> buscar(
            EstadoIncidencia estado,
            Long id_tipo_incidencia,
            Long id_insumo,
            Long id_producto,
            LocalDateTime desde,
            LocalDateTime hasta,
            Pageable pageable) {
        Specification<Incidencia> filtros = (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            if (estado != null) {
                predicados.add(cb.equal(root.get("estado"), estado));
            }
            if (id_tipo_incidencia != null) {
                predicados.add(cb.equal(root.get("tipoIncidencia").get("id_tipo_incidencia"),
                        id_tipo_incidencia));
            }
            if (id_insumo != null) {
                predicados.add(cb.equal(root.get("insumo").get("id_insumo"), id_insumo));
            }
            if (id_producto != null) {
                predicados.add(cb.equal(root.get("producto").get("id_producto"), id_producto));
            }
            if (desde != null) {
                predicados.add(cb.greaterThanOrEqualTo(root.get("fecha"), desde));
            }
            if (hasta != null) {
                predicados.add(cb.lessThanOrEqualTo(root.get("fecha"), hasta));
            }
            return cb.and(predicados.toArray(Predicate[]::new));
        };
        return findAll(filtros, pageable);
    }
}
