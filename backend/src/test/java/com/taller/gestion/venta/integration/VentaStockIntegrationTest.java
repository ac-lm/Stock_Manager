package com.taller.gestion.venta.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * VEN-10 de punta a punta contra PostgreSQL: descuento de stock en la misma transacción de la
 * venta, bloqueo con 409 cuando no alcanza el saldo, reintento sin doble descuento y reversión
 * por anulación (CAJA-07).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
@WithMockUser(username = VentaStockIntegrationTest.EMAIL, roles = "VENDEDOR")
class VentaStockIntegrationTest {

    static final String EMAIL = "ana.venta@taller.local";

    private static final long ID_USUARIO = 901L;
    private static final long ID_PRODUCTO = 903L;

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
                "INSERT INTO Usuario (id_usuario, nombre, email, password, rol, activo) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                ID_USUARIO, "Ana Venta", EMAIL, "hash", "VENDEDOR", true);
        jdbcTemplate.update(
                "INSERT INTO Producto (id_producto, nombre, precio, stock_actual, categoria) "
                        + "VALUES (?, ?, ?, ?, ?)",
                ID_PRODUCTO, "Taza VEN-10", new BigDecimal("100.00"),
                new BigDecimal("10.000"), "Cerámica");
        jdbcTemplate.update(
                "INSERT INTO Sesion_Caja (id_usuario_apertura, fecha_apertura, hora_apertura, "
                        + "monto_inicial, estado) VALUES (?, ?, ?, ?, ?)",
                ID_USUARIO, LocalDate.now(), LocalTime.now(),
                new BigDecimal("500.00"), "ABIERTA");
    }

    @AfterEach
    void limpiarDatos() {
        for (String tabla : List.of("Venta", "Detalle_Venta", "Movimiento_Stock",
                "Movimiento_Caja", "Producto", "Sesion_Caja", "Usuario")) {
            jdbcTemplate.update("DELETE FROM Auditoria WHERE tabla = ?", tabla);
        }
        jdbcTemplate.update("DELETE FROM Movimiento_Stock");
        jdbcTemplate.update("DELETE FROM Movimiento_Caja");
        jdbcTemplate.update("DELETE FROM Detalle_Venta");
        jdbcTemplate.update("DELETE FROM Venta");
        jdbcTemplate.update("DELETE FROM Sesion_Caja");
        jdbcTemplate.update("DELETE FROM Producto WHERE id_producto = ?", ID_PRODUCTO);
        jdbcTemplate.update("DELETE FROM Usuario WHERE id_usuario = ?", ID_USUARIO);
    }

    private String cuerpoVenta(String cantidad, String monto) {
        return """
                {
                  "detalles": [{"id_producto_fk": %d, "cantidad": %s}],
                  "pagos": [{"medioPago": "EFECTIVO", "monto": %s}]
                }
                """.formatted(ID_PRODUCTO, cantidad, monto);
    }

    private Long confirmarVenta(String cantidad, String monto) throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/ventas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoVenta(cantidad, monto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("CONFIRMADA"))
                .andReturn();
        JsonNode json = objectMapper.readTree(resultado.getResponse().getContentAsString());
        return json.get("id_venta").asLong();
    }

    private BigDecimal stockProducto() {
        return jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM Producto WHERE id_producto = ?",
                BigDecimal.class, ID_PRODUCTO);
    }

    @Test
    @DisplayName("Confirmar descuenta stock y registra una SALIDA vinculada por id_venta")
    void confirmarVenta_descuentaStockYRegistraSalida() throws Exception {
        Long idVenta = confirmarVenta("2.500", "250.00");

        assertThat(stockProducto()).isEqualByComparingTo("7.500");

        List<Map<String, Object>> movimientos = jdbcTemplate.queryForList(
                "SELECT tipo, motivo, cantidad, id_venta, id_usuario, observaciones "
                        + "FROM Movimiento_Stock");
        assertThat(movimientos).hasSize(1);
        Map<String, Object> salida = movimientos.get(0);
        assertThat(salida.get("TIPO")).isEqualTo("SALIDA");
        assertThat(salida.get("MOTIVO")).isEqualTo("AJUSTE");
        assertThat(new BigDecimal(salida.get("CANTIDAD").toString()))
                .isEqualByComparingTo("2.500");
        assertThat(((Number) salida.get("ID_VENTA")).longValue()).isEqualTo(idVenta);
        assertThat(((Number) salida.get("ID_USUARIO")).longValue()).isEqualTo(ID_USUARIO);
        assertThat(salida.get("OBSERVACIONES")).isEqualTo("Salida por venta #" + idVenta);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Caja WHERE id_venta = ? AND tipo = 'INGRESO'",
                Integer.class, idVenta)).isEqualTo(1);
    }

    @Test
    @DisplayName("Stock insuficiente devuelve 409 y no registra venta, cobro ni movimiento")
    void confirmarSinStock_fallaYRevierteTodo() throws Exception {
        mockMvc.perform(post("/api/ventas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoVenta("20.000", "2000.00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(
                        org.hamcrest.Matchers.containsString("Stock insuficiente")));

        assertThat(stockProducto()).isEqualByComparingTo("10.000");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Venta", Integer.class))
                .isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Detalle_Venta", Integer.class))
                .isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Movimiento_Stock",
                Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM Movimiento_Caja",
                Integer.class)).isZero();
    }

    @Test
    @DisplayName("Reintentar tras reponer stock descuenta una sola vez")
    void reintentarTrasReponerStock_noDescuentaDosVeces() throws Exception {
        String cuerpo = cuerpoVenta("12.000", "1200.00");
        mockMvc.perform(post("/api/ventas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isConflict());
        assertThat(stockProducto()).isEqualByComparingTo("10.000");

        jdbcTemplate.update("UPDATE Producto SET stock_actual = ? WHERE id_producto = ?",
                new BigDecimal("15.000"), ID_PRODUCTO);

        Long idVenta = confirmarVenta("12.000", "1200.00");

        assertThat(stockProducto()).isEqualByComparingTo("3.000");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Venta WHERE id_venta = ?", Integer.class, idVenta))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Stock WHERE tipo = 'SALIDA' AND id_venta = ?",
                Integer.class, idVenta)).isEqualTo(1);
    }

    @Test
    @DisplayName("Anular devuelve el stock con ENTRADA/DEVOLUCION vinculada a la venta")
    void anularVenta_revierteSalidaYDevuelveStock() throws Exception {
        Long idVenta = confirmarVenta("2.500", "250.00");
        assertThat(stockProducto()).isEqualByComparingTo("7.500");

        mockMvc.perform(put("/api/ventas/" + idVenta + "/anular")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\": \"Producto defectuoso\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ANULADA"));

        assertThat(stockProducto()).isEqualByComparingTo("10.000");
        List<Map<String, Object>> movimientos = jdbcTemplate.queryForList(
                "SELECT tipo, motivo, cantidad, id_venta FROM Movimiento_Stock "
                        + "ORDER BY id_movimiento_stock");
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos.get(0).get("TIPO")).isEqualTo("SALIDA");
        assertThat(movimientos.get(1).get("TIPO")).isEqualTo("ENTRADA");
        assertThat(movimientos.get(1).get("MOTIVO")).isEqualTo("DEVOLUCION");
        assertThat(new BigDecimal(movimientos.get(1).get("CANTIDAD").toString()))
                .isEqualByComparingTo("2.500");
        assertThat(((Number) movimientos.get(1).get("ID_VENTA")).longValue()).isEqualTo(idVenta);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM Movimiento_Caja WHERE id_venta = ?", Integer.class, idVenta))
                .isEqualTo(2);
    }
}
