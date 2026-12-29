package com.taller.gestion.reportes.service;

import com.taller.gestion.caja.entity.EstadoSesionCaja;
import com.taller.gestion.reportes.dto.CierreCajaFilaDTO;
import com.taller.gestion.reportes.dto.ReporteCierresCajaDTO;
import com.taller.gestion.reportes.repository.ReporteCierresCajaRepository;
import com.taller.gestion.reportes.repository.ResumenDetalleCierre;
import com.taller.gestion.reportes.repository.ResumenMovimientoCaja;
import com.taller.gestion.reportes.repository.ResumenSesionCaja;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReporteCierresCajaServiceTest {

    @Mock
    private ReporteCierresCajaRepository reporteCierresCajaRepository;
    @InjectMocks
    private ReporteCierresCajaService service;

    @Test
    @DisplayName("La marca corregida se propaga a la fila del reporte de cierres")
    void corregida_sePropagaALaFila() {
        when(reporteCierresCajaRepository.listarSesiones(any(), any(), any(), any()))
                .thenReturn(List.of(new ResumenSesionCaja(
                        1L, LocalDate.of(2026, 10, 1), LocalTime.of(9, 0),
                        LocalDate.of(2026, 10, 1), LocalTime.of(17, 0),
                        "Ana", "Luis", new BigDecimal("50.00"),
                        EstadoSesionCaja.CERRADA, true)));
        when(reporteCierresCajaRepository.listarDetalles(any(), any(), any(), any()))
                .thenReturn(List.<ResumenDetalleCierre>of());
        when(reporteCierresCajaRepository.listarMovimientos(any(), any(), any(), any()))
                .thenReturn(List.<ResumenMovimientoCaja>of());

        ReporteCierresCajaDTO reporte = service.cierresCaja(
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), null, null, null);

        assertThat(reporte.filas()).hasSize(1);
        assertThat(reporte.filas().get(0).corregida()).isTrue();
    }
}
