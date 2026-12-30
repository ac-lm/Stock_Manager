package com.taller.gestion.stock.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taller.gestion.costos.dto.CostoAnularDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaAnularDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaCreateDTO;
import com.taller.gestion.stock.dto.IngresoMercaderiaDetalleCreateDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Flujo completo de ingreso de mercadería (cabecera + detalle), movimientos de stock y costo
 * automático de Insumos. Verifica también la anulación trazable y los permisos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class IngresoMercaderiaIntegrationTest {

    static final String EMAIL_ADMIN = "admin.ingreso@taller.local";
    static final String EMAIL_VENDEDOR = "vendedor.ingreso@taller.local";

    private static final long ID_ADMIN = 811L;
    private static final long ID_VENDEDOR = 812L;
    private static final long ID_PROVEEDOR = 813L;
    private static final long ID_INSUMO = 814L;
    private static final long ID_PRODUCTO = 815L;
    private static final long ID_OTRO_INSUMO = 816L;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void prepararDatos() {
        jdbcTemplate.update(
                "INSERT INTO Usuario (id_usuario, nombre, email, password, rol, activo) VALUES (?,?,?,?,?,?)",
                ID_ADMIN, "Admin Ingreso", EMAIL_ADMIN, "hash", "ADMINISTRADOR", true);
        jdbcTemplate.update(
                "INSERT INTO Usuario (id_usuario, nombre, email, password, rol, activo) VALUES (?,?,?,?,?,?)",
                ID_VENDEDOR, "Vendedor Ingreso", EMAIL_VENDEDOR, "hash", "VENDEDOR", true);
        jdbcTemplate.update(
                "INSERT INTO Proveedor (id_proveedor, nombre,CUIT, telefono, tipo_producto) VALUES (?,?,?,?,?)",
                ID_PROVEEDOR, "Proveedor Ingreso", "30-11111111-1", "1111", "Insumos");
        jdbcTemplate.update(
                "INSERT INTO Insumo (id_insumo, nombre, stock_actual, unidad_medida, stock_minimo, costo) "
                        + "VALUES (?,?,?,?,?,?)",
                ID_INSUMO, "Tinta Ingreso", new BigDecimal("0.000"), "l", 1, new BigDecimal("10.00"));
        jdbcTemplate.update(
                "INSERT INTO Insumo (id_insumo, nombre, stock_actual, unidad_medida, stock_minimo, costo) "
                        + "VALUES (?,?,?,?,?,?)",
                ID_OTRO_INSUMO, "Papel Ingreso", new BigDecimal("2.000"), "kg", 1, new BigDecimal("20.00"));
        jdbcTemplate.update(
                "INSERT INTO Producto (id_producto, nombre, precio, stock_actual, categoria, unidad_venta) "
                        + "VALUES (?,?,?,?,?,?)",
                ID_PRODUCTO, "Banner Ingreso", new BigDecimal("100.00"),
                new BigDecimal("1.000"), "Impresión", "un");
        jdbcTemplate.update(
                "INSERT INTO tipo_costo (id_tipo_costo, nombre, nombre_normalizado, activo, reservado) "
                        + "VALUES (?,?,?,?,?)",
                817L, "Alquiler F-0001", "alquiler f 0001", true, false);
    }

    @AfterEach
    void limpiarDatos() {
        jdbcTemplate.update("DELETE FROM Auditoria WHERE tabla IN ('Costo', 'Ingreso_Mercaderia', 'Ingreso_Mercaderia_Detalle', 'Movimiento_Stock')");
        jdbcTemplate.update("DELETE FROM Movimiento_Stock");
        jdbcTemplate.update("DELETE FROM Ingreso_Mercaderia_Detalle");
        jdbcTemplate.update("DELETE FROM Ingreso_Mercaderia");
        jdbcTemplate.update("DELETE FROM Costo WHERE id_ingreso_mercaderia IS NOT NULL");
        jdbcTemplate.update("DELETE FROM Producto WHERE id_producto = ?", ID_PRODUCTO);
        jdbcTemplate.update("DELETE FROM Insumo WHERE id_insumo IN (?, ?)", ID_INSUMO, ID_OTRO_INSUMO);
        jdbcTemplate.update("DELETE FROM Proveedor WHERE id_proveedor = ?", ID_PROVEEDOR);
        jdbcTemplate.update("DELETE FROM tipo_costo WHERE id_tipo_costo = 817");
        jdbcTemplate.update("DELETE FROM Usuario WHERE id_usuario IN (?, ?)", ID_ADMIN, ID_VENDEDOR);
    }

    private IngresoMercaderiaCreateDTO alta(String comprobante, IngresoMercaderiaDetalleCreateDTO... lineas) {
        return new IngresoMercaderiaCreateDTO(
                ID_PROVEEDOR,
                LocalDate.of(2026, 11, 19),
                comprobante,
                "Recepción de prueba",
                List.of(lineas));
    }

    private IngresoMercaderiaDetalleCreateDTO lineaInsumo(Long id, String cantidad, String costo) {
        return lineaInsumo(id, cantidad, costo, "l");
    }

    private IngresoMercaderiaDetalleCreateDTO lineaInsumo(Long id, String cantidad, String costo, String unidad) {
        return new IngresoMercaderiaDetalleCreateDTO(id, null, new BigDecimal(cantidad), unidad, new BigDecimal(costo));
    }

    private IngresoMercaderiaDetalleCreateDTO lineaProducto(Long id, String cantidad, String costo) {
        return new IngresoMercaderiaDetalleCreateDTO(null, id, new BigDecimal(cantidad), "un", new BigDecimal(costo));
    }

    private String clave() {
        return UUID.randomUUID().toString();
    }

    private Long confirmar(IngresoMercaderiaCreateDTO dto) throws Exception {
        return confirmar(clave(), dto, HttpStatus.CREATED);
    }

    private Long confirmar(String clave, IngresoMercaderiaCreateDTO dto, HttpStatus estadoEsperado)
            throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/stock/ingresos")
                        .header("Idempotency-Key", clave)
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().is(estadoEsperado.value()))
                .andReturn();
        return objectMapper.readTree(resultado.getResponse().getContentAsString()).get("id_ingreso").asLong();
    }

    private Long idCostoDeIngreso(Long idIngreso) {
        return jdbcTemplate.queryForObject(
                "SELECT id_costo FROM Costo WHERE id_ingreso_mercaderia = ?", Long.class, idIngreso);
    }

    private BigDecimal stockInsumo(long id) {
        return jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM Insumo WHERE id_insumo = ?", BigDecimal.class, id);
    }

    private BigDecimal stockProducto(long id) {
        return jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM Producto WHERE id_producto = ?", BigDecimal.class, id);
    }

    @Test
    @DisplayName("Ingreso mixto: stock aumenta para todos, costo automático solo por insumos con fechaPago nula")
    void ingresoMixtoGeneraCostoSoloDeInsumos() throws Exception {
        Long idIngreso = confirmar(alta("A-0001",
                lineaInsumo(ID_INSUMO, "3.500", "10.00"),
                lineaProducto(ID_PRODUCTO, "2.000", "50.00")));

        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("3.500");
        assertThat(stockProducto(ID_PRODUCTO)).isEqualByComparingTo("3.000");

        List<Map<String, Object>> movimientos = jdbcTemplate.queryForList(
                "SELECT id_producto, id_insumo, tipo, motivo, cantidad, id_usuario, id_ingreso_mercaderia "
                        + "FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ? ORDER BY id_movimiento_stock",
                idIngreso);
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos).allSatisfy(m -> {
            assertThat(m.get("tipo")).isEqualTo("ENTRADA");
            assertThat(m.get("motivo")).isEqualTo("COMPRA");
            assertThat(m.get("id_usuario")).isEqualTo(ID_ADMIN);
            assertThat(m.get("id_ingreso_mercaderia")).isEqualTo(idIngreso);
        });

        Map<String, Object> costo = jdbcTemplate.queryForMap(
                "SELECT monto, fecha_pago, periodo_mes, periodo_anio, id_tipo_costo, id_usuario, "
                        + "id_ingreso_mercaderia, anulado FROM Costo WHERE id_ingreso_mercaderia = ?",
                idIngreso);
        assertThat(costo.get("monto")).isEqualTo(new BigDecimal("35.00"));
        assertThat(costo.get("fecha_pago")).isNull();
        assertThat(costo.get("periodo_mes")).isEqualTo(11);
        assertThat(costo.get("periodo_anio")).isEqualTo(2026);
        assertThat(costo.get("id_usuario")).isEqualTo(ID_ADMIN);
        assertThat(costo.get("anulado")).isEqualTo(false);
        Long idTipoInsumos = jdbcTemplate.queryForObject(
                "SELECT id_tipo_costo FROM tipo_costo WHERE nombre_normalizado = 'insumos'", Long.class);
        assertThat(costo.get("id_tipo_costo")).isEqualTo(idTipoInsumos);

        mockMvc.perform(get("/api/stock/ingresos/" + idIngreso)
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(135.00))
                .andExpect(jsonPath("$.totalInsumos").value(35.00))
                .andExpect(jsonPath("$.id_costo").value(idCostoDeIngreso(idIngreso)))
                .andExpect(jsonPath("$.detalles.length()").value(2));
    }

    @Test
    @DisplayName("Artículos repetidos al mismo costo se consolidan; a costo distinto se conservan separados")
    void repetidosSeConsolidanOConservanSegunCosto() throws Exception {
        Long idIngreso = confirmar(alta("B-0002",
                lineaInsumo(ID_INSUMO, "2.000", "10.00"),
                lineaInsumo(ID_INSUMO, "3.000", "10.00"),
                lineaInsumo(ID_INSUMO, "1.000", "12.00")));

        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("6.000");
        assertThat(countLineas(idIngreso)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT monto FROM Costo WHERE id_ingreso_mercaderia = ?", BigDecimal.class, idIngreso))
                .isEqualByComparingTo("62.00");
    }

    @Test
    @DisplayName("Ingreso solo de productos: no se crea costo de tipo Insumos")
    void ingresoSoloProductosSinCosto() throws Exception {
        Long idIngreso = confirmar(alta("C-0003",
                lineaProducto(ID_PRODUCTO, "4.000", "50.00")));

        assertThat(stockProducto(ID_PRODUCTO)).isEqualByComparingTo("5.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Costo WHERE id_ingreso_mercaderia = ?", Integer.class, idIngreso))
                .isZero();
    }

    @Test
    @DisplayName("Ingreso de un solo insumo: stock y costo automático")
    void ingresoUnSoloInsumo() throws Exception {
        Long idIngreso = confirmar(alta("D-0004", lineaInsumo(ID_OTRO_INSUMO, "1.500", "20.00", "kg")));

        assertThat(stockInsumo(ID_OTRO_INSUMO)).isEqualByComparingTo("3.500");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT monto FROM Costo WHERE id_ingreso_mercaderia = ?", BigDecimal.class, idIngreso))
                .isEqualByComparingTo("30.00");
    }

    @Test
    @DisplayName("Número de comprobante admite letras y ceros iniciales; clave nueva con comprobante activo repetido devuelve 409")
    void comprobanteTextoYReintentoSinIdempotencia() throws Exception {
        Long idIngreso = confirmar(alta("REM-0007", lineaInsumo(ID_INSUMO, "1.000", "10.00")));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT nro_comprobante FROM Ingreso_Mercaderia WHERE id_ingreso = ?",
                String.class, idIngreso)).isEqualTo("REM-0007");

        mockMvc.perform(post("/api/stock/ingresos")
                        .header("Idempotency-Key", clave())
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                alta("REM-0007", lineaInsumo(ID_INSUMO, "1.000", "10.00")))))
                .andExpect(status().isConflict());

        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("1.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Costo WHERE id_ingreso_mercaderia = ?", Integer.class, idIngreso))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Comprobante nulo: reintento con la misma clave devuelve 200 el ingreso existente sin duplicar stock ni costo")
    void comprobanteNuloReintentoConMismaClaveNoDuplica() throws Exception {
        String clave = clave();
        IngresoMercaderiaCreateDTO dto = alta(null, lineaInsumo(ID_INSUMO, "2.000", "10.00"));
        Long idIngreso = confirmar(clave, dto, HttpStatus.CREATED);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT nro_comprobante FROM Ingreso_Mercaderia WHERE id_ingreso = ?",
                String.class, idIngreso)).isNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT clave_idempotencia FROM Ingreso_Mercaderia WHERE id_ingreso = ?",
                String.class, idIngreso)).isEqualTo(clave);

        Long reintento = confirmar(clave, dto, HttpStatus.OK);
        assertThat(reintento).isEqualTo(idIngreso);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Ingreso_Mercaderia", Integer.class))
                .isEqualTo(1);
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("2.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Costo WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(1);

        // Otra clave con comprobante nulo es un ingreso distinto y sí se permite.
        Long otroIngreso = confirmar(clave(), alta(null, lineaInsumo(ID_INSUMO, "1.000", "10.00")),
                HttpStatus.CREATED);
        assertThat(otroIngreso).isNotEqualTo(idIngreso);
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("3.000");
    }

    @Test
    @DisplayName("Misma clave con contenido distinto devuelve 409 y no afecta stock ni costos")
    void mismaClaveContenidoDistintoDevuelveConflict() throws Exception {
        String clave = clave();
        confirmar(clave, alta(null, lineaInsumo(ID_INSUMO, "2.000", "10.00")), HttpStatus.CREATED);

        mockMvc.perform(post("/api/stock/ingresos")
                        .header("Idempotency-Key", clave)
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                alta(null, lineaInsumo(ID_INSUMO, "3.000", "10.00")))))
                .andExpect(status().isConflict());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Ingreso_Mercaderia", Integer.class))
                .isEqualTo(1);
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("2.000");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Costo", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Reintento tras anular: la clave queda consumida y no crea movimientos ni costos")
    void reintentoConClaveAnuladaNoCreaNada() throws Exception {
        String clave = clave();
        IngresoMercaderiaCreateDTO dto = alta(null, lineaInsumo(ID_INSUMO, "2.000", "10.00"));
        Long idIngreso = confirmar(clave, dto, HttpStatus.CREATED);
        var admin = SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR");

        mockMvc.perform(patch("/api/stock/ingresos/" + idIngreso + "/anulacion").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IngresoMercaderiaAnularDTO("Error de carga"))))
                .andExpect(status().isOk());

        Long reintento = confirmar(clave, dto, HttpStatus.OK);
        assertThat(reintento).isEqualTo(idIngreso);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT anulado FROM Ingreso_Mercaderia WHERE id_ingreso = ?", Boolean.class, idIngreso))
                .isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Ingreso_Mercaderia", Integer.class))
                .isEqualTo(1);
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("0.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT anulado FROM Costo WHERE id_ingreso_mercaderia = ?",
                Boolean.class, idIngreso)).isTrue();

        mockMvc.perform(post("/api/stock/ingresos")
                        .header("Idempotency-Key", clave)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                alta(null, lineaInsumo(ID_INSUMO, "3.000", "10.00")))))
                .andExpect(status().isConflict());

        // Una corrección necesita una clave nueva; con comprobante nulo puede volver a cargarse.
        Long corregido = confirmar(clave(), alta(null, lineaInsumo(ID_INSUMO, "3.000", "10.00")),
                HttpStatus.CREATED);
        assertThat(corregido).isNotEqualTo(idIngreso);
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("3.000");
    }

    @Test
    @DisplayName("Contenido equivalente con líneas reordenadas o consolidadas se reconoce como reintento")
    void contenidoEquivalenteSeReconoceComoReintento() throws Exception {
        String clave = clave();
        Long idIngreso = confirmar(clave, alta("A-0010",
                lineaInsumo(ID_INSUMO, "2.000", "10.00"),
                lineaProducto(ID_PRODUCTO, "1.000", "50.00")), HttpStatus.CREATED);

        Long reintento = confirmar(clave, alta("a-0010",
                lineaProducto(ID_PRODUCTO, "1.000", "50.00"),
                lineaInsumo(ID_INSUMO, "1.000", "10.00"),
                lineaInsumo(ID_INSUMO, "1.000", "10.00")), HttpStatus.OK);

        assertThat(reintento).isEqualTo(idIngreso);
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("2.000");
        assertThat(stockProducto(ID_PRODUCTO)).isEqualByComparingTo("2.000");
    }

    @Test
    @DisplayName("La cabecera Idempotency-Key es obligatoria")
    void faltaClaveIdempotenciaDevuelve400() throws Exception {
        mockMvc.perform(post("/api/stock/ingresos")
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                alta(null, lineaInsumo(ID_INSUMO, "1.000", "10.00")))))
                .andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Ingreso_Mercaderia", Integer.class))
                .isZero();
    }

    @Test
    @DisplayName("Validaciones: cantidad/unidad/costo inválidos y selección simultánea de producto e insumo")
    void validacionesInvalidas() throws Exception {
        var admin = SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR");

        mockMvc.perform(post("/api/stock/ingresos").with(admin)
                        .header("Idempotency-Key", clave())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(alta("E-1",
                                new IngresoMercaderiaDetalleCreateDTO(
                                        ID_INSUMO, ID_PRODUCTO, new BigDecimal("1"), "l", new BigDecimal("10.00"))))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/stock/ingresos").with(admin)
                        .header("Idempotency-Key", clave())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(alta("E-2",
                                new IngresoMercaderiaDetalleCreateDTO(
                                        ID_INSUMO, null, new BigDecimal("0"), "l", new BigDecimal("10.00"))))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/stock/ingresos").with(admin)
                        .header("Idempotency-Key", clave())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(alta("E-3",
                                new IngresoMercaderiaDetalleCreateDTO(
                                        ID_INSUMO, null, new BigDecimal("1"), "kg", new BigDecimal("10.00"))))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/stock/ingresos").with(admin)
                        .header("Idempotency-Key", clave())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(alta("E-4",
                                new IngresoMercaderiaDetalleCreateDTO(
                                        ID_INSUMO, null, new BigDecimal("1"), "l", new BigDecimal("0"))))))
                .andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Ingreso_Mercaderia", Integer.class))
                .isZero();
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("0.000");
    }

    @Test
    @DisplayName("Costo generado por ingreso: no editable ni anulable desde CRUD manual")
    void costoAutomaticoBloqueaEdicionYAnulacionManual() throws Exception {
        Long idIngreso = confirmar(alta("F-0001", lineaInsumo(ID_INSUMO, "1.000", "10.00")));
        Long idCosto = idCostoDeIngreso(idIngreso);
        var admin = SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR");

        mockMvc.perform(patch("/api/costos/" + idCosto + "/anulacion").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CostoAnularDTO("Manual"))))
                .andExpect(status().isConflict());

        Long idTipoAlquiler = jdbcTemplate.queryForObject(
                "SELECT id_tipo_costo FROM tipo_costo WHERE nombre = 'Alquiler F-0001'", Long.class);
        String update = """
                {"id_tipo_costo":%d,"descripcion":"Editado","monto":999.00,
                 "fechaPago":"2026-11-19","periodoMes":11,"periodoAnio":2026}
                """.formatted(idTipoAlquiler);
        mockMvc.perform(put("/api/costos/" + idCosto).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isConflict());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT anulado FROM Costo WHERE id_costo = ?", Boolean.class, idCosto)).isFalse();
    }

    @Test
    @DisplayName("Anulación: compensa stock, anula costo y deja trazabilidad")
    void anulacionCompensaStockYCosto() throws Exception {
        Long idIngreso = confirmar(alta("G-0001",
                lineaInsumo(ID_INSUMO, "3.000", "10.00"),
                lineaProducto(ID_PRODUCTO, "2.000", "50.00")));
        Long idCosto = idCostoDeIngreso(idIngreso);
        var admin = SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR");

        mockMvc.perform(patch("/api/stock/ingresos/" + idIngreso + "/anulacion").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new IngresoMercaderiaAnularDTO("Comprobante duplicado"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anulado").value(true))
                .andExpect(jsonPath("$.motivoAnulacion").value("Comprobante duplicado"))
                .andExpect(jsonPath("$.id_usuario_anulacion").value(ID_ADMIN));

        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("0.000");
        assertThat(stockProducto(ID_PRODUCTO)).isEqualByComparingTo("1.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT anulado FROM Costo WHERE id_costo = ?", Boolean.class, idCosto)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ? "
                        + "AND tipo = 'SALIDA' AND motivo = 'DEVOLUCION'", Integer.class, idIngreso))
                .isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(4);
    }

    @Test
    @DisplayName("Anulación rechazada si la mercadería ya se consumió y dejaría stock negativo")
    void anulacionRechazadaSiStockInsuficiente() throws Exception {
        Long idIngreso = confirmar(alta("H-0001", lineaInsumo(ID_INSUMO, "3.000", "10.00")));
        Long idCosto = idCostoDeIngreso(idIngreso);

        // Consumo posterior del insumo: solo queda 1.000 en stock.
        jdbcTemplate.update(
                "INSERT INTO Movimiento_Stock (id_producto, id_insumo, tipo, cantidad, motivo, "
                        + "id_usuario, fecha_hora, observaciones) VALUES (NULL, ?, 'SALIDA', ?, 'MERMA', ?, NOW(), ?)",
                ID_INSUMO, new BigDecimal("2.000"), ID_ADMIN, "Consumo posterior");
        jdbcTemplate.update("UPDATE Insumo SET stock_actual = ? WHERE id_insumo = ?",
                new BigDecimal("1.000"), ID_INSUMO);

        mockMvc.perform(patch("/api/stock/ingresos/" + idIngreso + "/anulacion")
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new IngresoMercaderiaAnularDTO("Error de carga"))))
                .andExpect(status().isConflict());

        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("1.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT anulado FROM Ingreso_Mercaderia WHERE id_ingreso = ?", Boolean.class, idIngreso))
                .isFalse();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT anulado FROM Costo WHERE id_costo = ?", Boolean.class, idCosto)).isFalse();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ? "
                        + "AND tipo = 'SALIDA' AND motivo = 'DEVOLUCION'", Integer.class, idIngreso))
                .isZero();
    }

    @Test
    @DisplayName("Acceso anónimo 401 y vendedor 403 en endpoints de ingreso")
    void permisos() throws Exception {
        String body = objectMapper.writeValueAsString(alta("I-0001",
                lineaInsumo(ID_INSUMO, "1.000", "10.00")));

        mockMvc.perform(post("/api/stock/ingresos")
                        .header("Idempotency-Key", clave())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/stock/ingresos")
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_VENDEDOR).roles("VENDEDOR")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/stock/ingresos")
                        .header("Idempotency-Key", clave())
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_VENDEDOR).roles("VENDEDOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Ingreso_Mercaderia", Integer.class))
                .isZero();
    }

    @Test
    @DisplayName("Una ruta sin regla específica requiere sesión y permite al vendedor autenticado")
    void rutaSinReglaEspecificaRequiereSesion() throws Exception {
        mockMvc.perform(get("/api/catalogo/insumos"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/catalogo/insumos")
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_VENDEDOR).roles("VENDEDOR")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Dos solicitudes concurrentes con la misma clave confirman un solo ingreso")
    void mismaClaveConcurrenteEsIdempotente() throws Exception {
        String clave = clave();
        String body = objectMapper.writeValueAsString(alta("IDEMPOTENCIA-CONCURRENTE-001",
                lineaInsumo(ID_INSUMO, "1.000", "10.00")));
        CountDownLatch inicio = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> primero = executor.submit(() -> {
                inicio.await();
                return confirmarConcurrente(clave, body);
            });
            Future<Integer> segundo = executor.submit(() -> {
                inicio.await();
                return confirmarConcurrente(clave, body);
            });
            inicio.countDown();

            assertThat(List.of(primero.get(15, TimeUnit.SECONDS), segundo.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(HttpStatus.CREATED.value(), HttpStatus.OK.value());
        } finally {
            executor.shutdownNow();
        }

        Long idIngreso = jdbcTemplate.queryForObject(
                "SELECT id_ingreso FROM Ingreso_Mercaderia WHERE nro_comprobante = ?",
                Long.class, "IDEMPOTENCIA-CONCURRENTE-001");
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("1.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Ingreso_Mercaderia WHERE clave_idempotencia = ?",
                Integer.class, clave)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Costo WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(1);
    }

    @Test
    @DisplayName("Dos ingresos concurrentes con el mismo comprobante solo confirman uno")
    void comprobanteDuplicadoConcurrenteSoloAfectaStockUnaVez() throws Exception {
        String body = objectMapper.writeValueAsString(alta("CONCURRENTE-001",
                lineaInsumo(ID_INSUMO, "1.000", "10.00")));
        CountDownLatch inicio = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> primero = executor.submit(() -> {
                inicio.await();
                return confirmarConcurrente(clave(), body);
            });
            Future<Integer> segundo = executor.submit(() -> {
                inicio.await();
                return confirmarConcurrente(clave(), body);
            });
            inicio.countDown();

            assertThat(List.of(primero.get(15, TimeUnit.SECONDS), segundo.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(HttpStatus.CREATED.value(), HttpStatus.CONFLICT.value());
        } finally {
            executor.shutdownNow();
        }

        Long idIngreso = jdbcTemplate.queryForObject(
                "SELECT id_ingreso FROM Ingreso_Mercaderia WHERE nro_comprobante = ?",
                Long.class, "CONCURRENTE-001");
        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("1.000");
        assertThat(countLineas(idIngreso)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Costo WHERE id_ingreso_mercaderia = ?",
                Integer.class, idIngreso)).isEqualTo(1);
    }

    @Test
    @DisplayName("Dos anulaciones concurrentes solo generan una compensación")
    void anularConcurrenteSoloRevierteStockUnaVez() throws Exception {
        Long idAAnular = confirmar(alta("ANULACION-CONCURRENTE-001",
                lineaInsumo(ID_INSUMO, "1.000", "10.00")));
        confirmar(alta("ANULACION-CONCURRENTE-002",
                lineaInsumo(ID_INSUMO, "1.000", "10.00")));
        String body = objectMapper.writeValueAsString(
                new IngresoMercaderiaAnularDTO("Prueba de anulación concurrente"));
        CountDownLatch inicio = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> primero = executor.submit(() -> {
                inicio.await();
                return anularConcurrente(idAAnular, body);
            });
            Future<Integer> segundo = executor.submit(() -> {
                inicio.await();
                return anularConcurrente(idAAnular, body);
            });
            inicio.countDown();

            assertThat(List.of(primero.get(15, TimeUnit.SECONDS), segundo.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(HttpStatus.OK.value(), HttpStatus.CONFLICT.value());
        } finally {
            executor.shutdownNow();
        }

        assertThat(stockInsumo(ID_INSUMO)).isEqualByComparingTo("1.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE id_ingreso_mercaderia = ? "
                        + "AND tipo = 'SALIDA' AND motivo = 'DEVOLUCION'",
                Integer.class, idAAnular)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT anulado FROM Ingreso_Mercaderia WHERE id_ingreso = ?",
                Boolean.class, idAAnular)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT anulado FROM Costo WHERE id_ingreso_mercaderia = ?",
                Boolean.class, idAAnular)).isTrue();
    }

    private int confirmarConcurrente(String clave, String body) throws Exception {
        return mockMvc.perform(post("/api/stock/ingresos")
                        .header("Idempotency-Key", clave)
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getStatus();
    }

    private int anularConcurrente(Long idIngreso, String body) throws Exception {
        return mockMvc.perform(patch("/api/stock/ingresos/{id}/anulacion", idIngreso)
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("Costos manuales siguen exigiendo fechaPago")
    void costoManualExigeFechaPago() throws Exception {
        Long idTipo = jdbcTemplate.queryForObject(
                "SELECT id_tipo_costo FROM tipo_costo WHERE nombre = 'Alquiler F-0001'", Long.class);
        String body = """
                {"id_tipo_costo":%d,"descripcion":"Alquiler","monto":100.00,
                 "fechaPago":null,"periodoMes":11,"periodoAnio":2026}
                """.formatted(idTipo);

        mockMvc.perform(post("/api/costos")
                        .with(SecurityMockMvcRequestPostProcessors.user(EMAIL_ADMIN).roles("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    private int countLineas(Long idIngreso) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Ingreso_Mercaderia_Detalle WHERE id_ingreso = ?",
                Integer.class, idIngreso);
    }
}
