package com.taller.gestion.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Cabecera y líneas para confirmar un ingreso de mercadería.")
public record IngresoMercaderiaCreateDTO(

        @Schema(description = "Id del proveedor", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "El proveedor es obligatorio")
        Long idProveedor,

        @Schema(description = "Fecha real de recepción", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-19")
        @NotNull(message = "La fecha de recepción es obligatoria")
        LocalDate fechaRecepcion,

        @Schema(description = "Número de comprobante o remito", nullable = true, example = "A-0001")
        @Size(max = 50, message = "El número de comprobante admite hasta 50 caracteres")
        String numeroComprobante,

        @Schema(description = "Observaciones", nullable = true)
        @Size(max = 150, message = "Las observaciones admiten hasta 150 caracteres")
        String observaciones,

        @Schema(description = "Líneas del ingreso", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty(message = "El ingreso debe tener al menos una línea")
        List<@Valid IngresoMercaderiaDetalleCreateDTO> detalles
) {
}
