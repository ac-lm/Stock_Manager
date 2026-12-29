package com.taller.gestion.catalogo.dto;

import java.math.BigDecimal;

public record ProductoResponseDTO(
        Long id_producto,
        String nombre,
        BigDecimal precio,
        BigDecimal stockActual,
        String categoria,
        String unidadVenta,
        BigDecimal stockMinimo
) {
    /** Constructor de compatibilidad para llamadas que no informan unidad ni mínimo. */
    public ProductoResponseDTO(Long id_producto, String nombre, BigDecimal precio,
                               BigDecimal stockActual, String categoria) {
        this(id_producto, nombre, precio, stockActual, categoria, null, null);
    }
}
