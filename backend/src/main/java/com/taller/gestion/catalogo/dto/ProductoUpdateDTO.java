package com.taller.gestion.catalogo.dto;

import java.math.BigDecimal;

/**
 * El stock no se edita desde el catálogo: se modifica con movimientos de {@code StockService}.
 * {@code unidadVenta} y {@code stockMinimo} reemplazan los valores guardados: {@code null} los
 * deja sin definir.
 */
public record ProductoUpdateDTO(
        String nombre,
        BigDecimal precio,
        String categoria,
        String unidadVenta,
        BigDecimal stockMinimo
) {
    /** Constructor de compatibilidad para llamadas que no informan unidad ni mínimo. */
    public ProductoUpdateDTO(String nombre, BigDecimal precio, String categoria) {
        this(nombre, precio, categoria, null, null);
    }
}
