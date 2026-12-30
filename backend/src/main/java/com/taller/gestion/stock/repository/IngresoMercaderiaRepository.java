package com.taller.gestion.stock.repository;

import com.taller.gestion.stock.entity.IngresoMercaderia;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface IngresoMercaderiaRepository extends JpaRepository<IngresoMercaderia, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM IngresoMercaderia i WHERE i.id_ingreso = :id")
    Optional<IngresoMercaderia> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"proveedor", "usuario", "usuarioAnulacion", "detalles", "detalles.insumo", "detalles.producto"})
    @Query("SELECT i FROM IngresoMercaderia i WHERE i.id_ingreso = :id")
    Optional<IngresoMercaderia> findDetalleById(@Param("id") Long id);

    @Query("""
            SELECT COUNT(i) > 0 FROM IngresoMercaderia i
            WHERE i.proveedor.id_proveedor = :idProveedor
              AND LOWER(i.numeroComprobante) = LOWER(:numeroComprobante)
              AND i.anulado = false
            """)
    boolean existsComprobanteActivo(@Param("idProveedor") Long idProveedor,
                                    @Param("numeroComprobante") String numeroComprobante);

    @EntityGraph(attributePaths = {"proveedor", "usuario", "usuarioAnulacion", "detalles", "detalles.insumo", "detalles.producto"})
    @Query("SELECT i FROM IngresoMercaderia i WHERE i.claveIdempotencia = :clave")
    Optional<IngresoMercaderia> findByIdempotencia(@Param("clave") String clave);

    @EntityGraph(attributePaths = {"proveedor", "usuario", "usuarioAnulacion", "detalles", "detalles.insumo", "detalles.producto"})
    @Query("SELECT i FROM IngresoMercaderia i ORDER BY i.fechaRecepcion DESC, i.id_ingreso DESC")
    Page<IngresoMercaderia> listar(Pageable pageable);
}
