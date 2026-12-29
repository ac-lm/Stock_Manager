package com.taller.gestion.catalogo.dto;

import java.math.BigDecimal;

public record ProductoCreateDTO(
        String nombre,
        BigDecimal precio,
        BigDecimal stockActual,
        String categoria,
        String unidadVenta,
        BigDecimal stockMinimo
) {
    /** Constructor de compatibilidad para llamadas que no informan unidad ni mínimo. */
    public ProductoCreateDTO(String nombre, BigDecimal precio, BigDecimal stockActual,
                             String categoria) {
        this(nombre, precio, stockActual, categoria, null, null);
    }
}
