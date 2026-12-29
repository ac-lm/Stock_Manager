package com.taller.gestion.stock.controller;

import com.taller.gestion.stock.dto.IngresoMercaderiaAnularDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaCreateDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaResponseDTO;
import com.taller.gestion.stock.service.IngresoMercaderiaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stock/ingresos")
@RequiredArgsConstructor
public class IngresoMercaderiaController implements IngresoMercaderiaApi {

    private final IngresoMercaderiaService ingresoMercaderiaService;

    @GetMapping
    public Page<IngresoMercaderiaResponseDTO> listar(
            @PageableDefault(size = 10, sort = {"fechaRecepcion", "id_ingreso"},
                    direction = Sort.Direction.DESC) Pageable pageable) {
        return ingresoMercaderiaService.listar(pageable);
    }

    @GetMapping("/{id_ingreso}")
    public IngresoMercaderiaResponseDTO obtener(@PathVariable Long id_ingreso) {
        return ingresoMercaderiaService.obtener(id_ingreso);
    }

    @PostMapping
    public ResponseEntity<IngresoMercaderiaResponseDTO> confirmar(
            @RequestHeader(value = "Idempotency-Key", required = false) String claveIdempotencia,
            @Valid @RequestBody IngresoMercaderiaCreateDTO dto) {
        IngresoMercaderiaService.ResultadoConfirmacion resultado =
                ingresoMercaderiaService.confirmar(claveIdempotencia, dto);
        return ResponseEntity.status(resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(resultado.ingreso());
    }

    @PatchMapping("/{id_ingreso}/anulacion")
    public IngresoMercaderiaResponseDTO anular(@PathVariable Long id_ingreso,
                                                @Valid @RequestBody IngresoMercaderiaAnularDTO dto) {
        return ingresoMercaderiaService.anular(id_ingreso, dto);
    }
}
