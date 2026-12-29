package com.taller.gestion.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Datos para anular un ingreso de mercadería.")
public record IngresoMercaderiaAnularDTO(
        @Schema(description = "Motivo de la anulación", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "Comprobante cargado por error")
        @NotBlank(message = "El motivo de anulación es obligatorio")
        @Size(max = 255, message = "El motivo admite hasta 255 caracteres")
        String motivo
) {
}
