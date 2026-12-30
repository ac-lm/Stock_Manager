package com.taller.gestion.proveedores.repository;

import com.taller.gestion.proveedores.entity.Proveedor;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProveedorRepository extends JpaRepository<Proveedor, Long> {

    List<Proveedor> findAllByOrderByNombreAsc();

    boolean existsByCuit(String cuit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Proveedor p WHERE p.id_proveedor = :id")
    Optional<Proveedor> findByIdForUpdate(@Param("id") Long id);
}
