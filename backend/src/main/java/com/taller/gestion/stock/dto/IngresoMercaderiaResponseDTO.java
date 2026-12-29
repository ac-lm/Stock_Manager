package com.taller.gestion.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Ingreso de mercadería confirmado.")
public record IngresoMercaderiaResponseDTO(
        @Schema(description = "Id del ingreso") Long id_ingreso,
        @Schema(description = "Id del proveedor") Long id_proveedor,
        @Schema(description = "Nombre del proveedor") String proveedor,
        @Schema(description = "Fecha real de recepción") LocalDate fechaRecepcion,
        @Schema(description = "Número de comprobante o remito", nullable = true) String numeroComprobante,
        @Schema(description = "Id del usuario que registró el ingreso") Long id_usuario,
        @Schema(description = "Nombre del usuario que registró el ingreso") String usuario,
        @Schema(description = "Observaciones", nullable = true) String observaciones,
        @Schema(description = "Si el ingreso fue anulado") boolean anulado,
        @Schema(description = "Motivo de anulación", nullable = true) String motivoAnulacion,
        @Schema(description = "Id del usuario que anuló", nullable = true) Long id_usuario_anulacion,
        @Schema(description = "Fecha/hora de anulación", nullable = true) LocalDateTime fechaAnulacion,
        @Schema(description = "Total de líneas") BigDecimal total,
        @Schema(description = "Total de líneas de insumos (base del costo automático)") BigDecimal totalInsumos,
        @Schema(description = "Id del costo automático generado, si corresponde", nullable = true) Long id_costo,
        @Schema(description = "Líneas del ingreso") List<IngresoMercaderiaDetalleResponseDTO> detalles
) {
}
