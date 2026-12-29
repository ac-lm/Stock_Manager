package com.taller.gestion.reportes.service;

import com.taller.gestion.reportes.dto.ReporteStockActualDTO;
import com.taller.gestion.reportes.dto.StockActualFilaDTO;
import com.taller.gestion.reportes.dto.TipoArticuloStock;
import com.taller.gestion.reportes.repository.ReporteStockActualRepository;
import com.taller.gestion.reportes.repository.ResumenStockActual;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReporteStockActualServiceTest {

    @Mock
    private ReporteStockActualRepository reporteStockActualRepository;
    @Mock
    private Clock clock;
    @InjectMocks
    private ReporteStockActualService service;

    private ResumenStockActual producto(long id, String nombre, String categoria,
                                         String unidad, String stock, Integer minimo) {
        return new ResumenStockActual(id, "PRODUCTO", nombre, categoria, unidad,
                new BigDecimal(stock), minimo);
    }

    private ResumenStockActual insumo(long id, String nombre, String unidad,
                                      String stock, Integer minimo) {
        return new ResumenStockActual(id, "INSUMO", nombre, null, unidad,
                new BigDecimal(stock), minimo);
    }

    @Test
    @DisplayName("Los productos muestran su unidad de venta y su mínimo; nulo es N/A")
    void productosConUnidadYMinimo() {
        Clock reloj = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneOffset.UTC);
        when(clock.withZone(org.mockito.ArgumentMatchers.any(java.time.ZoneId.class)))
                .thenReturn(reloj);
        when(reporteStockActualRepository.consultar(null, null)).thenReturn(List.of(
                producto(1L, "Café", "Bebidas", "kg", "2.000", 5),
                producto(2L, "Torta", null, null, "10.000", null),
                insumo(10L, "Harina", "kg", "2.000", 5)));

        ReporteStockActualDTO reporte = service.stockActual(null, null, false);

        assertThat(reporte.filas()).hasSize(3);
        StockActualFilaDTO cafe = reporte.filas().get(2);
        assertThat(cafe.unidad()).isEqualTo("kg");
        assertThat(cafe.stockMinimo()).isEqualTo(5);
        assertThat(cafe.falta()).isEqualByComparingTo("3.000");
        assertThat(cafe.bajoMinimo()).isTrue();

        StockActualFilaDTO torta = reporte.filas().get(1);
        assertThat(torta.unidad()).isNull();
        assertThat(torta.stockMinimo()).isNull();
        assertThat(torta.falta()).isNull();
        assertThat(torta.bajoMinimo()).isFalse();
    }
}
