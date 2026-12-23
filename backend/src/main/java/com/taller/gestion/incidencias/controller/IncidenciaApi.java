package com.taller.gestion.incidencias.controller;

import com.taller.gestion.common.exception.ErrorResponse;
import com.taller.gestion.incidencias.dto.IncidenciaCreateDTO;
import com.taller.gestion.incidencias.dto.IncidenciaResolucionDTO;
import com.taller.gestion.incidencias.dto.IncidenciaResponseDTO;
import com.taller.gestion.incidencias.dto.IncidenciaUpdateDTO;
import com.taller.gestion.incidencias.entity.EstadoIncidencia;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;

@Tag(name = "Incidencias",
        description = "Registro, consulta y resolución de incidencias de stock. "
                + "Todos los endpoints requieren sesión iniciada. El usuario de alta y de "
                + "resolución se toma de la sesión (FK a Usuario). Al resolver, la incidencia "
                + "se cierra y se descuenta el stock de los artículos afectados con motivo "
                + "MERMA en la misma transacción; si no alcanza el saldo se devuelve 409 y "
                + "no se registra ningún cambio.")
public interface IncidenciaApi {

    @Operation(summary = "Listar incidencias",
            description = "Paginado y ordenado por fecha descendente por defecto. "
                    + "Admite filtros combinables por estado, tipo, producto, insumo y rango de fechas.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de incidencias"),
            @ApiResponse(responseCode = "400", description = "Filtro inválido",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    Page<IncidenciaResponseDTO> listar(
            @Parameter(description = "ABIERTA o CERRADA") EstadoIncidencia estado,
            @Parameter(description = "Id del tipo de incidencia", example = "1")
            Long id_tipo_incidencia,
            @Parameter(description = "Id del insumo afectado", example = "1") Long id_insumo,
            @Parameter(description = "Id del producto afectado", example = "1") Long id_producto,
            @Parameter(description = "Desde (ISO: AAAA-MM-DDTHH:mm:ss)",
                    example = "2026-11-01T00:00:00") LocalDateTime desde,
            @Parameter(description = "Hasta (ISO: AAAA-MM-DDTHH:mm:ss)",
                    example = "2026-11-30T23:59:59") LocalDateTime hasta,
            @ParameterObject Pageable pageable);

    @Operation(summary = "Registrar una incidencia",
            description = "El usuario se toma de la sesión y el estado inicial es ABIERTA. "
                    + "Debe indicar al menos un producto o un insumo y una cantidad mayor a cero. "
                    + "El tipo debe estar activo. No descuenta stock hasta la resolución.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Incidencia registrada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos o tipo inactivo",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe el tipo o el artículo",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    ResponseEntity<IncidenciaResponseDTO> crearIncidencia(IncidenciaCreateDTO dto);

    @Operation(summary = "Obtener una incidencia")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Incidencia encontrada"),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe la incidencia",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    IncidenciaResponseDTO obtenerIncidencia(
            @Parameter(description = "Id de la incidencia", example = "1") Long id_incidencia);

    @Operation(summary = "Modificar una incidencia abierta",
            description = "No se permite modificar una incidencia cerrada.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Incidencia actualizada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos o tipo inactivo",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe la incidencia o el artículo",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "La incidencia está cerrada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    IncidenciaResponseDTO actualizarIncidencia(
            @Parameter(description = "Id de la incidencia", example = "1") Long id_incidencia,
            IncidenciaUpdateDTO dto);

    @Operation(summary = "Resolver una incidencia y descontar stock",
            description = "Registra la resolución adoptada, el usuario de la sesión y la fecha de "
                    + "resolución, descuenta cantidadAfectada del producto y/o insumo afectados "
                    + "con motivo MERMA y marca la incidencia como CERRADA. Si alguno de los "
                    + "saldos es insuficiente, se revierte toda la operación y la incidencia "
                    + "permanece ABIERTA.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Incidencia resuelta y stock descontado"),
            @ApiResponse(responseCode = "400", description = "Falta la resolución adoptada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe la incidencia",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Ya está cerrada o stock insuficiente",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    IncidenciaResponseDTO resolverIncidencia(
            @Parameter(description = "Id de la incidencia", example = "1") Long id_incidencia,
            IncidenciaResolucionDTO dto);

    @Operation(summary = "Eliminar una incidencia abierta",
            description = "No se permite eliminar una incidencia cerrada.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Incidencia eliminada"),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe la incidencia",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "La incidencia está cerrada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    ResponseEntity<Void> eliminarIncidencia(
            @Parameter(description = "Id de la incidencia", example = "1") Long id_incidencia);
}
