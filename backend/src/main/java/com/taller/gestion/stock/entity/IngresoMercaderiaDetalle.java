package com.taller.gestion.stock.entity;

import com.taller.gestion.catalogo.entity.Insumo;
import com.taller.gestion.catalogo.entity.Producto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Línea de un ingreso de mercadería. Cada línea referencia exactamente un insumo o un producto.
 * El costo de adquisición se conserva en la línea; solo las líneas de insumo alimentan el costo
 * automático de tipo Insumos.
 */
@Entity
@Table(name = "Ingreso_Mercaderia_Detalle")
@Getter
@Setter
@NoArgsConstructor
public class IngresoMercaderiaDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_ingreso")
    private Long id_detalle_ingreso;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_ingreso", nullable = false)
    private IngresoMercaderia ingreso;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_insumo")
    private Insumo insumo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_producto")
    private Producto producto;

    @Column(name = "cantidad", precision = 12, scale = 3, nullable = false)
    private BigDecimal cantidad;

    @Column(name = "unidad_medida", length = 50, nullable = false)
    private String unidadMedida;

    @Column(name = "costo_unitario", precision = 12, scale = 2, nullable = false)
    private BigDecimal costoUnitario;
}
