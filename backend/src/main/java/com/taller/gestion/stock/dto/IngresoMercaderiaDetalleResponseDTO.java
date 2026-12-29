package com.taller.gestion.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Línea de un ingreso de mercadería.")
public record IngresoMercaderiaDetalleResponseDTO(
        @Schema(description = "Id de la línea") Long id_detalle_ingreso,
        @Schema(description = "Id del insumo, si corresponde", nullable = true) Long id_insumo,
        @Schema(description = "Nombre del insumo", nullable = true) String nombreInsumo,
        @Schema(description = "Id del producto, si corresponde", nullable = true) Long id_producto,
        @Schema(description = "Nombre del producto", nullable = true) String nombreProducto,
        @Schema(description = "Cantidad recibida") BigDecimal cantidad,
        @Schema(description = "Unidad de medida") String unidadMedida,
        @Schema(description = "Costo unitario de adquisición") BigDecimal costoUnitario,
        @Schema(description = "Subtotal de la línea") BigDecimal subtotal
) {
}
