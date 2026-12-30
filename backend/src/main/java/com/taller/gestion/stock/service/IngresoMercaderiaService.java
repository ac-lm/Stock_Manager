package com.taller.gestion.stock.service;

import com.taller.gestion.catalogo.entity.Insumo;
import com.taller.gestion.catalogo.entity.Producto;
import com.taller.gestion.catalogo.repository.InsumoRepository;
import com.taller.gestion.catalogo.repository.ProductoRepository;
import com.taller.gestion.common.exception.DatosInvalidosException;
import com.taller.gestion.common.exception.OperacionNoPermitidaException;
import com.taller.gestion.common.exception.RecursoNoEncontradoException;
import com.taller.gestion.costos.entity.Costo;
import com.taller.gestion.costos.repository.CostoRepository;
import com.taller.gestion.costos.service.CostoService;
import com.taller.gestion.proveedores.entity.Proveedor;
import com.taller.gestion.proveedores.repository.ProveedorRepository;
import com.taller.gestion.stock.dto.IngresoMercaderiaAnularDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaCreateDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaDetalleCreateDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaDetalleResponseDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaResponseDTO;
import com.taller.gestion.stock.entity.IngresoMercaderia;
import com.taller.gestion.stock.entity.IngresoMercaderiaDetalle;
import com.taller.gestion.stock.repository.IngresoMercaderiaRepository;
import com.taller.gestion.usuario.entity.Usuario;
import com.taller.gestion.usuario.service.UsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class IngresoMercaderiaService {

    private final IngresoMercaderiaRepository ingresoRepository;
    private final ProveedorRepository proveedorRepository;
    private final ProductoRepository productoRepository;
    private final InsumoRepository insumoRepository;
    private final CostoRepository costoRepository;
    private final StockService stockService;
    private final CostoService costoService;
    private final UsuarioService usuarioService;

    @Transactional(readOnly = true)
    public Page<IngresoMercaderiaResponseDTO> listar(Pageable pageable) {
        return ingresoRepository.listar(pageable)
                .map(this::mapearDetalle);
    }

    @Transactional(readOnly = true)
    public IngresoMercaderiaResponseDTO obtener(Long idIngreso) {
        IngresoMercaderia ingreso = ingresoRepository.findDetalleById(idIngreso)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Ingreso de mercadería no encontrado con ID: " + idIngreso));
        return mapearDetalle(ingreso);
    }

    public record ResultadoConfirmacion(IngresoMercaderiaResponseDTO ingreso, boolean creado) {
    }

    @Transactional
    public ResultadoConfirmacion confirmar(String claveIdempotencia, IngresoMercaderiaCreateDTO dto) {
        String clave = validarClaveIdempotencia(claveIdempotencia);
        Usuario usuario = usuarioService.obtenerAutenticado();
        Proveedor proveedor = proveedorRepository.findByIdForUpdate(dto.idProveedor())
                .orElseThrow(() -> new DatosInvalidosException("El proveedor no existe"));

        String numeroComprobante = normalizar(dto.numeroComprobante());
        String observaciones = normalizar(dto.observaciones());
        List<LineaNormalizada> lineas = normalizarLineas(dto.detalles());
        ContenidoConfirmable contenido = contenidoDe(
                proveedor.getId_proveedor(), dto.fechaRecepcion(), numeroComprobante, observaciones, lineas);

        Optional<IngresoMercaderia> existente = ingresoRepository.findByIdempotencia(clave);
        if (existente.isPresent()) {
            if (!mismoContenido(existente.get(), contenido)) {
                throw new OperacionNoPermitidaException(
                        "La clave Idempotency-Key ya fue utilizada con otro contenido",
                        "IDEMPOTENCY_KEY_EN_USO");
            }
            // Replay: no se vuelven a afectar stock ni costos, incluso si el ingreso fue anulado.
            return new ResultadoConfirmacion(obtener(existente.get().getId_ingreso()), false);
        }

        if (numeroComprobante != null
                && ingresoRepository.existsComprobanteActivo(proveedor.getId_proveedor(), numeroComprobante)) {
            throw new OperacionNoPermitidaException(
                    "Ya existe un ingreso activo con el mismo comprobante para este proveedor",
                    "COMPROBANTE_DUPLICADO");
        }

        IngresoMercaderia ingreso = new IngresoMercaderia();
        ingreso.setProveedor(proveedor);
        ingreso.setFechaRecepcion(dto.fechaRecepcion());
        ingreso.setNumeroComprobante(numeroComprobante);
        ingreso.setClaveIdempotencia(clave);
        ingreso.setUsuario(usuario);
        ingreso.setObservaciones(observaciones);

        for (LineaNormalizada linea : lineas) {
            IngresoMercaderiaDetalle detalle = new IngresoMercaderiaDetalle();
            detalle.setInsumo(linea.insumo);
            detalle.setProducto(linea.producto);
            detalle.setCantidad(linea.cantidad);
            detalle.setUnidadMedida(linea.unidadMedida);
            detalle.setCostoUnitario(linea.costoUnitario);
            ingreso.agregarDetalle(detalle);
        }

        IngresoMercaderia guardado = ingresoRepository.save(ingreso);

        BigDecimal totalInsumos = BigDecimal.ZERO;
        for (IngresoMercaderiaDetalle detalle : guardado.getDetalles()) {
            String obs = "Ingreso de mercadería #" + guardado.getId_ingreso();
            stockService.ingresarPorIngresoMercaderia(
                    guardado.getId_ingreso(),
                    detalle.getProducto() != null ? detalle.getProducto().getId_producto() : null,
                    detalle.getInsumo() != null ? detalle.getInsumo().getId_insumo() : null,
                    detalle.getCantidad(),
                    obs);

            if (detalle.getInsumo() != null) {
                totalInsumos = totalInsumos.add(subtotal(detalle));
            }
        }

        if (totalInsumos.compareTo(BigDecimal.ZERO) > 0) {
            costoService.crearCostoAutomaticoPorIngreso(
                    guardado.getId_ingreso(),
                    totalInsumos,
                    guardado.getFechaRecepcion(),
                    usuario);
        }

        return new ResultadoConfirmacion(obtener(guardado.getId_ingreso()), true);
    }

    @Transactional
    public IngresoMercaderiaResponseDTO anular(Long idIngreso, IngresoMercaderiaAnularDTO dto) {
        IngresoMercaderia ingreso = ingresoRepository.findByIdForUpdate(idIngreso)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Ingreso de mercadería no encontrado con ID: " + idIngreso));
        if (ingreso.isAnulado()) {
            throw new OperacionNoPermitidaException("El ingreso ya está anulado");
        }

        Usuario usuario = usuarioService.obtenerAutenticado();
        String motivo = normalizar(dto.motivo());
        if (motivo == null) {
            throw new DatosInvalidosException("El motivo de anulación es obligatorio");
        }

        // Revertir stock primero: si no hay saldo suficiente, falla y no se anula nada.
        stockService.revertirStockDeIngreso(idIngreso, motivo);
        costoService.anularCostoPorIngreso(idIngreso, usuario, motivo);

        ingreso.setAnulado(true);
        ingreso.setMotivoAnulacion(motivo);
        ingreso.setUsuarioAnulacion(usuario);
        ingreso.setFechaAnulacion(LocalDateTime.now());

        return obtener(idIngreso);
    }

    private List<LineaNormalizada> normalizarLineas(List<IngresoMercaderiaDetalleCreateDTO> detalles) {
        if (detalles == null || detalles.isEmpty()) {
            throw new DatosInvalidosException("El ingreso debe tener al menos una línea");
        }

        Map<String, LineaNormalizada> consolidadas = new LinkedHashMap<>();
        for (IngresoMercaderiaDetalleCreateDTO dto : detalles) {
            LineaNormalizada linea = validarLinea(dto);
            String clave = linea.claveConsolidacion();
            LineaNormalizada existente = consolidadas.get(clave);
            if (existente != null) {
                existente.cantidad = existente.cantidad.add(linea.cantidad);
            } else {
                consolidadas.put(clave, linea);
            }
        }
        return new ArrayList<>(consolidadas.values());
    }

    private LineaNormalizada validarLinea(IngresoMercaderiaDetalleCreateDTO dto) {
        if (dto == null) {
            throw new DatosInvalidosException("La línea del ingreso es obligatoria");
        }
        boolean tieneProducto = dto.idProducto() != null;
        boolean tieneInsumo = dto.idInsumo() != null;
        if (tieneProducto == tieneInsumo) {
            throw new DatosInvalidosException(
                    "Cada línea debe indicar exactamente un producto o un insumo");
        }
        if (dto.cantidad() == null || dto.cantidad().compareTo(BigDecimal.ZERO) <= 0) {
            throw new DatosInvalidosException("La cantidad debe ser mayor a cero");
        }
        if (dto.costoUnitario() == null || dto.costoUnitario().compareTo(BigDecimal.ZERO) <= 0) {
            throw new DatosInvalidosException("El costo unitario debe ser mayor a cero");
        }
        String unidad = normalizar(dto.unidadMedida());
        if (unidad == null) {
            throw new DatosInvalidosException("La unidad de medida es obligatoria");
        }

        LineaNormalizada linea = new LineaNormalizada();
        linea.cantidad = dto.cantidad();
        linea.costoUnitario = dto.costoUnitario();
        linea.unidadMedida = unidad;

        if (tieneInsumo) {
            Insumo insumo = insumoRepository.findById(dto.idInsumo())
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "Insumo no encontrado con ID: " + dto.idInsumo()));
            validarUnidad(unidad, insumo.getUnidadMedida(), "insumo", insumo.getNombre());
            linea.insumo = insumo;
        } else {
            Producto producto = productoRepository.findById(dto.idProducto())
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "Producto no encontrado con ID: " + dto.idProducto()));
            if (producto.getUnidadVenta() != null && !producto.getUnidadVenta().isBlank()) {
                validarUnidad(unidad, producto.getUnidadVenta(), "producto", producto.getNombre());
            }
            linea.producto = producto;
        }
        return linea;
    }

    private void validarUnidad(String unidadLinea, String unidadCatalogo, String tipo, String nombre) {
        if (unidadCatalogo == null || unidadCatalogo.isBlank()) {
            return;
        }
        if (!unidadLinea.equalsIgnoreCase(unidadCatalogo.trim())) {
            throw new DatosInvalidosException(
                    "La unidad de medida no coincide con la del " + tipo + " '" + nombre + "'");
        }
    }

    private IngresoMercaderiaResponseDTO mapearDetalle(IngresoMercaderia ingreso) {
        List<IngresoMercaderiaDetalleResponseDTO> detalles = ingreso.getDetalles().stream()
                .map(this::mapearDetalleLinea)
                .toList();
        BigDecimal total = detalles.stream()
                .map(IngresoMercaderiaDetalleResponseDTO::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalInsumos = ingreso.getDetalles().stream()
                .filter(d -> d.getInsumo() != null)
                .map(this::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Long idCosto = costoRepository.findById_ingreso_mercaderia(ingreso.getId_ingreso())
                .map(Costo::getId_costo)
                .orElse(null);

        return new IngresoMercaderiaResponseDTO(
                ingreso.getId_ingreso(),
                ingreso.getProveedor() != null ? ingreso.getProveedor().getId_proveedor() : null,
                ingreso.getProveedor() != null ? ingreso.getProveedor().getNombre() : null,
                ingreso.getFechaRecepcion(),
                ingreso.getNumeroComprobante(),
                ingreso.getUsuario() != null ? ingreso.getUsuario().getId_usuario() : null,
                ingreso.getUsuario() != null ? ingreso.getUsuario().getNombre() : null,
                ingreso.getObservaciones(),
                ingreso.isAnulado(),
                ingreso.getMotivoAnulacion(),
                ingreso.getUsuarioAnulacion() != null ? ingreso.getUsuarioAnulacion().getId_usuario() : null,
                ingreso.getFechaAnulacion(),
                total,
                totalInsumos,
                idCosto,
                detalles
        );
    }

    private IngresoMercaderiaDetalleResponseDTO mapearDetalleLinea(IngresoMercaderiaDetalle detalle) {
        return new IngresoMercaderiaDetalleResponseDTO(
                detalle.getId_detalle_ingreso(),
                detalle.getInsumo() != null ? detalle.getInsumo().getId_insumo() : null,
                detalle.getInsumo() != null ? detalle.getInsumo().getNombre() : null,
                detalle.getProducto() != null ? detalle.getProducto().getId_producto() : null,
                detalle.getProducto() != null ? detalle.getProducto().getNombre() : null,
                detalle.getCantidad(),
                detalle.getUnidadMedida(),
                detalle.getCostoUnitario(),
                subtotal(detalle)
        );
    }

    private BigDecimal subtotal(IngresoMercaderiaDetalle detalle) {
        return detalle.getCantidad().multiply(detalle.getCostoUnitario()).setScale(2, RoundingMode.HALF_UP);
    }

    private String validarClaveIdempotencia(String clave) {
        String normalizada = normalizar(clave);
        if (normalizada == null) {
            throw new DatosInvalidosException("La cabecera Idempotency-Key es obligatoria");
        }
        if (normalizada.length() > 100) {
            throw new DatosInvalidosException("La cabecera Idempotency-Key admite hasta 100 caracteres");
        }
        return normalizada;
    }

    private ContenidoConfirmable contenidoDe(Long idProveedor, LocalDate fechaRecepcion,
                                             String numeroComprobante, String observaciones,
                                             List<LineaNormalizada> lineas) {
        List<String> firmas = lineas.stream()
                .map(LineaNormalizada::firma)
                .sorted()
                .toList();
        return new ContenidoConfirmable(
                idProveedor,
                fechaRecepcion,
                compararTexto(numeroComprobante),
                observaciones,
                firmas);
    }

    private boolean mismoContenido(IngresoMercaderia existente, ContenidoConfirmable contenido) {
        ContenidoConfirmable guardado = new ContenidoConfirmable(
                existente.getProveedor().getId_proveedor(),
                existente.getFechaRecepcion(),
                compararTexto(existente.getNumeroComprobante()),
                existente.getObservaciones(),
                existente.getDetalles().stream()
                        .map(d -> firmaLinea(
                                d.getInsumo() != null ? d.getInsumo().getId_insumo() : null,
                                d.getProducto() != null ? d.getProducto().getId_producto() : null,
                                d.getCantidad(),
                                d.getUnidadMedida(),
                                d.getCostoUnitario()))
                        .sorted()
                        .toList());
        return guardado.equals(contenido);
    }

    private static String firmaLinea(Long idInsumo, Long idProducto, BigDecimal cantidad,
                                     String unidadMedida, BigDecimal costoUnitario) {
        String articulo = idInsumo != null ? "I:" + idInsumo : "P:" + idProducto;
        return articulo
                + "|C:" + numeroCanonico(costoUnitario)
                + "|Q:" + numeroCanonico(cantidad)
                + "|U:" + unidadMedida.trim().toLowerCase(Locale.ROOT);
    }

    private static String numeroCanonico(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString();
    }

    private static String compararTexto(String valor) {
        return valor == null ? null : valor.toLowerCase(Locale.ROOT);
    }

    private String normalizar(String valor) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ContenidoConfirmable(
            Long idProveedor,
            LocalDate fechaRecepcion,
            String numeroComprobante,
            String observaciones,
            List<String> firmasLineas) {
    }

    private static final class LineaNormalizada {
        private Insumo insumo;
        private Producto producto;
        private BigDecimal cantidad;
        private String unidadMedida;
        private BigDecimal costoUnitario;

        private String claveConsolidacion() {
            String articulo = insumo != null ? "I:" + insumo.getId_insumo() : "P:" + producto.getId_producto();
            return articulo + "|C:" + numeroCanonico(costoUnitario);
        }

        private String firma() {
            return firmaLinea(
                    insumo != null ? insumo.getId_insumo() : null,
                    producto != null ? producto.getId_producto() : null,
                    cantidad,
                    unidadMedida,
                    costoUnitario);
        }
    }
}
