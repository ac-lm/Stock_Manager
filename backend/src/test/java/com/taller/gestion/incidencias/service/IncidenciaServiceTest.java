package com.taller.gestion.incidencias.service;

import com.taller.gestion.catalogo.entity.Insumo;
import com.taller.gestion.catalogo.entity.Producto;
import com.taller.gestion.catalogo.service.InsumoService;
import com.taller.gestion.catalogo.service.ProductoService;
import com.taller.gestion.common.exception.DatosInvalidosException;
import com.taller.gestion.common.exception.OperacionNoPermitidaException;
import com.taller.gestion.common.exception.RecursoNoEncontradoException;
import com.taller.gestion.incidencias.dto.IncidenciaCreateDTO;
import com.taller.gestion.incidencias.dto.IncidenciaResolucionDTO;
import com.taller.gestion.incidencias.dto.IncidenciaResponseDTO;
import com.taller.gestion.incidencias.dto.IncidenciaUpdateDTO;
import com.taller.gestion.incidencias.entity.EstadoIncidencia;
import com.taller.gestion.incidencias.entity.Incidencia;
import com.taller.gestion.incidencias.entity.TipoIncidencia;
import com.taller.gestion.incidencias.repository.IncidenciaRepository;
import com.taller.gestion.stock.entity.MotivoMovimientoStock;
import com.taller.gestion.stock.service.StockService;
import com.taller.gestion.usuario.entity.Rol;
import com.taller.gestion.usuario.entity.Usuario;
import com.taller.gestion.usuario.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IncidenciaServiceTest {

    @Mock
    private IncidenciaRepository incidenciaRepository;

    @Mock
    private TipoIncidenciaService tipoIncidenciaService;

    @Mock
    private InsumoService insumoService;

    @Mock
    private ProductoService productoService;

    @Mock
    private UsuarioService usuarioService;

    @Mock
    private StockService stockService;

    @InjectMocks
    private IncidenciaService incidenciaService;

    @Test
    void crearSinProductoNiInsumoLanzaError() {
        IncidenciaCreateDTO dto = new IncidenciaCreateDTO(
                1L, null, null, new BigDecimal("1.000"), "Rotura", null);

        assertThatThrownBy(() -> incidenciaService.crearIncidencia(dto))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("al menos un producto o un insumo");

        verifyNoInteractions(incidenciaRepository, tipoIncidenciaService, usuarioService, stockService);
    }

    @Test
    void crearConCantidadCeroLanzaError() {
        IncidenciaCreateDTO dto = new IncidenciaCreateDTO(
                1L, 2L, null, BigDecimal.ZERO, "Rotura", null);

        assertThatThrownBy(() -> incidenciaService.crearIncidencia(dto))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("mayor a cero");

        verifyNoInteractions(incidenciaRepository, tipoIncidenciaService, usuarioService, stockService);
    }

    @Test
    void crearConTipoInactivoLanzaError() {
        IncidenciaCreateDTO dto = new IncidenciaCreateDTO(
                1L, 2L, null, new BigDecimal("1.000"), "Rotura", null);

        when(tipoIncidenciaService.obtenerActivoPorId(1L))
                .thenThrow(new DatosInvalidosException("El tipo de incidencia está inactivo"));

        assertThatThrownBy(() -> incidenciaService.crearIncidencia(dto))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("inactivo");

        verify(incidenciaRepository, never()).save(any());
        verifyNoInteractions(usuarioService, stockService);
    }

    @Test
    void crearConProductoEInsumoGuardaAmbosYUsuarioDeSesion() {
        when(tipoIncidenciaService.obtenerActivoPorId(1L)).thenReturn(tipoActivo());
        when(insumoService.obtenerPorId(2L)).thenReturn(insumo(2L, "Tinta"));
        when(productoService.obtenerPorId(3L)).thenReturn(producto(3L, "Banner"));
        when(usuarioService.obtenerAutenticado()).thenReturn(usuario(7L, "Ana"));
        when(incidenciaRepository.save(any(Incidencia.class))).thenAnswer(invocation -> {
            Incidencia guardada = invocation.getArgument(0);
            guardada.setId_incidencia(99L);
            return guardada;
        });

        IncidenciaCreateDTO dto = new IncidenciaCreateDTO(
                1L, 2L, 3L, new BigDecimal("1.500"), "Rotura", "Se rompió");

        IncidenciaResponseDTO response = incidenciaService.crearIncidencia(dto);

        assertThat(response.id_incidencia()).isEqualTo(99L);
        assertThat(response.id_tipo_incidencia()).isEqualTo(1L);
        assertThat(response.id_insumo()).isEqualTo(2L);
        assertThat(response.id_producto()).isEqualTo(3L);
        assertThat(response.cantidadAfectada()).isEqualByComparingTo("1.500");
        assertThat(response.estado()).isEqualTo(EstadoIncidencia.ABIERTA);
        assertThat(response.fecha()).isNotNull();
        assertThat(response.id_usuario()).isEqualTo(7L);
        assertThat(response.usuario()).isEqualTo("Ana");
        assertThat(response.resolucionAdoptada()).isNull();
        verifyNoInteractions(stockService);
    }

    @Test
    void resolverIncidenciaDescuentaStockCierraYRegistraUsuarioDeSesion() {
        Incidencia incidencia = incidenciaAbierta();
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));
        when(incidenciaRepository.save(any(Incidencia.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(usuarioService.obtenerAutenticado()).thenReturn(usuario(8L, "Luis"));

        IncidenciaResponseDTO response = incidenciaService.resolverIncidencia(
                5L, new IncidenciaResolucionDTO("Se reemplazó la pieza"));

        verify(stockService).descontarInsumo(2L, new BigDecimal("1.000"),
                MotivoMovimientoStock.MERMA);
        assertThat(response.estado()).isEqualTo(EstadoIncidencia.CERRADA);
        assertThat(response.resolucionAdoptada()).isEqualTo("Se reemplazó la pieza");
        assertThat(response.id_usuario_resolucion()).isEqualTo(8L);
        assertThat(response.usuarioResolucion()).isEqualTo("Luis");
        assertThat(response.fechaResolucion()).isNotNull();
    }

    @Test
    void resolverIncidenciaMixtaDescuentaProductoEInsumo() {
        Incidencia incidencia = incidenciaAbierta();
        incidencia.setProducto(producto(3L, "Banner"));
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));
        when(incidenciaRepository.save(any(Incidencia.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(usuarioService.obtenerAutenticado()).thenReturn(usuario(8L, "Luis"));

        IncidenciaResponseDTO response = incidenciaService.resolverIncidencia(
                5L, new IncidenciaResolucionDTO("Se descartó todo"));

        verify(stockService).descontarProducto(3L, new BigDecimal("1.000"),
                MotivoMovimientoStock.MERMA);
        verify(stockService).descontarInsumo(2L, new BigDecimal("1.000"),
                MotivoMovimientoStock.MERMA);
        assertThat(response.estado()).isEqualTo(EstadoIncidencia.CERRADA);
    }

    @Test
    void resolverConStockInsuficientePropagaConflictoYSinGuardar() {
        Incidencia incidencia = incidenciaAbierta();
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));
        when(usuarioService.obtenerAutenticado()).thenReturn(usuario(8L, "Luis"));
        when(stockService.descontarInsumo(2L, new BigDecimal("1.000"),
                MotivoMovimientoStock.MERMA))
                .thenThrow(new OperacionNoPermitidaException("Stock insuficiente para el insumo"));

        assertThatThrownBy(() -> incidenciaService.resolverIncidencia(
                5L, new IncidenciaResolucionDTO("Se descartó")))
                .isInstanceOf(OperacionNoPermitidaException.class)
                .hasMessageContaining("Stock insuficiente");

        assertThat(incidencia.getEstado()).isEqualTo(EstadoIncidencia.ABIERTA);
        verify(incidenciaRepository, never()).save(any());
    }

    @Test
    void resolverDosVecesLanzaConflicto() {
        Incidencia incidencia = incidenciaAbierta();
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));
        when(incidenciaRepository.save(any(Incidencia.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(usuarioService.obtenerAutenticado()).thenReturn(usuario(8L, "Luis"));

        incidenciaService.resolverIncidencia(
                5L, new IncidenciaResolucionDTO("Primera resolución"));

        assertThatThrownBy(() -> incidenciaService.resolverIncidencia(
                5L, new IncidenciaResolucionDTO("Segunda resolución")))
                .isInstanceOf(OperacionNoPermitidaException.class)
                .hasMessageContaining("ya está cerrada");
    }

    @Test
    void resolverConResolucionVaciaLanzaError() {
        Incidencia incidencia = incidenciaAbierta();
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));

        assertThatThrownBy(() -> incidenciaService.resolverIncidencia(
                5L, new IncidenciaResolucionDTO("   ")))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("obligatoria");

        assertThat(incidencia.getEstado()).isEqualTo(EstadoIncidencia.ABIERTA);
        verify(incidenciaRepository, never()).save(any());
        verifyNoInteractions(usuarioService, stockService);
    }

    @Test
    void eliminarIncidenciaCerradaLanzaConflicto() {
        Incidencia incidencia = incidenciaAbierta();
        incidencia.setEstado(EstadoIncidencia.CERRADA);
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));

        assertThatThrownBy(() -> incidenciaService.eliminarIncidencia(5L))
                .isInstanceOf(OperacionNoPermitidaException.class)
                .hasMessageContaining("cerrada");

        verify(incidenciaRepository, never()).delete(any(Incidencia.class));
    }

    @Test
    void eliminarIncidenciaAbiertaLaBorra() {
        Incidencia incidencia = incidenciaAbierta();
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));

        incidenciaService.eliminarIncidencia(5L);

        verify(incidenciaRepository).delete(incidencia);
    }

    @Test
    void actualizarIncidenciaCerradaLanzaConflicto() {
        Incidencia incidencia = incidenciaAbierta();
        incidencia.setEstado(EstadoIncidencia.CERRADA);
        when(incidenciaRepository.findById(5L)).thenReturn(Optional.of(incidencia));

        IncidenciaUpdateDTO dto = new IncidenciaUpdateDTO(
                1L, 2L, null, BigDecimal.ONE, null, null);

        assertThatThrownBy(() -> incidenciaService.actualizarIncidencia(5L, dto))
                .isInstanceOf(OperacionNoPermitidaException.class)
                .hasMessageContaining("cerrada");

        verify(incidenciaRepository, never()).save(any());
    }

    @Test
    void obtenerIncidenciaInexistenteLanzaNoEncontrado() {
        when(incidenciaRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> incidenciaService.obtenerIncidencia(404L))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("404");
    }

    private TipoIncidencia tipoActivo() {
        TipoIncidencia tipo = new TipoIncidencia();
        tipo.setId_tipo_incidencia(1L);
        tipo.setNombre("Rotura");
        tipo.setActivo(true);
        return tipo;
    }

    private Insumo insumo(Long id, String nombre) {
        Insumo insumo = new Insumo();
        insumo.setId_insumo(id);
        insumo.setNombre(nombre);
        insumo.setStockActual(new BigDecimal("10.000"));
        insumo.setUnidadMedida("unidad");
        insumo.setStockMinimo(1);
        insumo.setCosto(new BigDecimal("100.00"));
        return insumo;
    }

    private Producto producto(Long id, String nombre) {
        Producto producto = new Producto();
        producto.setId_producto(id);
        producto.setNombre(nombre);
        producto.setPrecio(new BigDecimal("500.00"));
        producto.setStockActual(new BigDecimal("5.000"));
        producto.setCategoria("Impresión");
        return producto;
    }

    private Usuario usuario(Long id, String nombre) {
        Usuario usuario = new Usuario();
        usuario.setId_usuario(id);
        usuario.setNombre(nombre);
        usuario.setEmail("ana@taller.local");
        usuario.setPassword("hash");
        usuario.setRol(Rol.VENDEDOR);
        usuario.setActivo(true);
        return usuario;
    }

    private Incidencia incidenciaAbierta() {
        Incidencia incidencia = new Incidencia();
        incidencia.setId_incidencia(5L);
        incidencia.setTipoIncidencia(tipoActivo());
        incidencia.setInsumo(insumo(2L, "Tinta"));
        incidencia.setCantidadAfectada(new BigDecimal("1.000"));
        incidencia.setDescripcion("Rotura de tinta");
        incidencia.setEstado(EstadoIncidencia.ABIERTA);
        incidencia.setFecha(LocalDateTime.now().minusHours(1));
        incidencia.setUsuario(usuario(7L, "Ana"));
        return incidencia;
    }
}
