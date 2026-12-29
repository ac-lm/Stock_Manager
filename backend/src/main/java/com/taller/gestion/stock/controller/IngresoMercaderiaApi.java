package com.taller.gestion.stock.controller;

import com.taller.gestion.common.exception.ErrorResponse;
import com.taller.gestion.stock.dto.IngresoMercaderiaAnularDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaCreateDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaResponseDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

@Tag(name = "Ingresos de mercadería",
        description = "Registro y anulación de ingresos de mercadería. "
                + "Solo administradores. Al confirmar un ingreso se actualiza stock y, si hay "
                + "insumos, se genera automáticamente el costo de tipo Insumos.")
public interface IngresoMercaderiaApi {

    @Operation(summary = "Listar ingresos de mercadería")
    @ApiResponse(responseCode = "200", description = "Página de ingresos")
    Page<IngresoMercaderiaResponseDTO> listar(@ParameterObject Pageable pageable);

    @Operation(summary = "Obtener un ingreso de mercadería")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ingreso encontrado"),
            @ApiResponse(responseCode = "404", description = "No existe el ingreso",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    IngresoMercaderiaResponseDTO obtener(@Parameter(description = "Id del ingreso", example = "1") Long id_ingreso);

    @Operation(summary = "Confirmar un ingreso de mercadería",
            description = "Crea la cabecera y las líneas, actualiza stock y genera el costo automático de insumos si corresponde. "
                    + "Operación transaccional e idempotente por la cabecera Idempotency-Key: el cliente genera un UUID nuevo "
                    + "para cada ingreso intencional y lo reutiliza en los reintentos de ese envío. Si la clave ya existe con el "
                    + "mismo contenido devuelve el ingreso ya creado (200) sin volver a afectar stock ni costos, incluso si está "
                    + "anulado; si el contenido difiere responde 409. La clave queda consumida tras una anulación.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ingreso confirmado"),
            @ApiResponse(responseCode = "200", description = "Reintento con la misma clave y contenido: se devuelve el ingreso existente"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos o falta la cabecera Idempotency-Key",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Proveedor/artículo no encontrado",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Clave reutilizada con contenido distinto o comprobante activo repetido",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    ResponseEntity<IngresoMercaderiaResponseDTO> confirmar(
            @Parameter(in = ParameterIn.HEADER, name = "Idempotency-Key", required = true,
                    description = "UUID generado por el cliente para este envío y reutilizado en sus reintentos",
                    example = "6b3b1f9e-5f14-4c22-9b6a-3d1f8f4a2c10")
            String claveIdempotencia,
            IngresoMercaderiaCreateDTO dto);

    @Operation(summary = "Anular un ingreso de mercadería",
            description = "Registra movimientos compensatorios y anula el costo automático generado. Falla si la reversión deja stock negativo.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ingreso anulado"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe el ingreso",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "No se puede anular",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    IngresoMercaderiaResponseDTO anular(Long id_ingreso, IngresoMercaderiaAnularDTO dto);
}
