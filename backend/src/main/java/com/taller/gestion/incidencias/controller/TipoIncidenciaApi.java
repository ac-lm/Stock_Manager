package com.taller.gestion.incidencias.controller;

import com.taller.gestion.common.exception.ErrorResponse;
import com.taller.gestion.incidencias.dto.TipoIncidenciaCreateDTO;
import com.taller.gestion.incidencias.dto.TipoIncidenciaResponseDTO;
import com.taller.gestion.incidencias.dto.TipoIncidenciaUpdateDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

import java.util.List;

@Tag(name = "Tipos de incidencia",
        description = "Alta, modificación y baja lógica de los tipos de incidencia. "
                + "Todos los endpoints requieren sesión iniciada. La baja lógica desactiva el "
                + "tipo para no romper el historial de incidencias existentes; los tipos "
                + "inactivos no se pueden usar al registrar o modificar incidencias.")
public interface TipoIncidenciaApi {

    @Operation(summary = "Listar tipos de incidencia",
            description = "Incluye activos e inactivos, ordenados por nombre.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Lista de tipos de incidencia"),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    ResponseEntity<List<TipoIncidenciaResponseDTO>> listarTipos();

    @Operation(summary = "Registrar un tipo de incidencia",
            description = "Se crea activo. El nombre no puede repetirse.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Tipo de incidencia creado"),
            @ApiResponse(responseCode = "400", description = "Nombre obligatorio o inválido",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Ya existe un tipo con ese nombre",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    ResponseEntity<TipoIncidenciaResponseDTO> crearTipo(TipoIncidenciaCreateDTO dto);

    @Operation(summary = "Modificar un tipo de incidencia",
            description = "Permite cambiar el nombre y activar o desactivar el tipo.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tipo de incidencia modificado"),
            @ApiResponse(responseCode = "400", description = "Nombre obligatorio o inválido",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe el tipo",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Ya existe un tipo con ese nombre",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    TipoIncidenciaResponseDTO actualizarTipo(
            @Parameter(description = "Id del tipo de incidencia", example = "1")
            Long id_tipo_incidencia,
            TipoIncidenciaUpdateDTO dto);

    @Operation(summary = "Dar de baja un tipo de incidencia",
            description = "Baja lógica: marca el tipo como inactivo sin borrar el historial.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Tipo de incidencia desactivado"),
            @ApiResponse(responseCode = "401", description = "No hay una sesión iniciada",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No existe el tipo",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    ResponseEntity<Void> eliminarTipo(
            @Parameter(description = "Id del tipo de incidencia", example = "1")
            Long id_tipo_incidencia);
}
