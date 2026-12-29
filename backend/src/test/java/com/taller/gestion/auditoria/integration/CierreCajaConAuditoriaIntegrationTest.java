package com.taller.gestion.auditoria.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taller.gestion.caja.dto.AbrirCajaDTO;
import com.taller.gestion.caja.dto.CerrarCajaDTO;
import com.taller.gestion.caja.dto.CorreccionCierreDTO;
import com.taller.gestion.caja.dto.MovimientoCajaCreateDTO;
import com.taller.gestion.caja.entity.ConceptoMovimientoCaja;
import com.taller.gestion.caja.entity.MedioPago;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regresión del 500 al cerrar caja con auditoría activa: los dos {@code CierreCajaDetalle}
 * tienen clave compuesta asignada, así que {@code save()} encola dos inserts y el
 * {@code POST_INSERT} de auditoría disparaba un auto-flush reentrante sobre el mismo
 * {@code EntityInsertAction}, terminando en {@code duplicate key}. La auditoría ahora se
 * escribe en una transacción independiente ({@code REQUIRES_NEW}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "logging.level.com.taller.gestion.auditoria.listener.AuditoriaEntityListener=OFF"
})
@WithMockUser(username = CierreCajaConAuditoriaIntegrationTest.ADMIN_EMAIL, roles = "ADMINISTRADOR")
class CierreCajaConAuditoriaIntegrationTest {

    static final String ADMIN_EMAIL = "admin.cierre@taller.local";
    private static final Long ID_ADMIN = 972L;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void prepararAdmin() {
        jdbcTemplate.update(
                "INSERT INTO usuario (id_usuario, nombre, email, password, rol, activo) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                ID_ADMIN, "Admin Cierre", ADMIN_EMAIL, "hash", "ADMINISTRADOR", true);
    }

    @AfterEach
    void limpiar() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS fallar_auditoria_trigger ON auditoria");
        jdbcTemplate.execute("DROP FUNCTION IF EXISTS fallar_auditoria()");
        jdbcTemplate.update("DELETE FROM auditoria");
        jdbcTemplate.update("DELETE FROM cierre_caja_detalle");
        jdbcTemplate.update("DELETE FROM movimiento_caja");
        jdbcTemplate.update("DELETE FROM sesion_caja");
        jdbcTemplate.update("DELETE FROM usuario WHERE id_usuario = ?", ID_ADMIN);
    }

    @Test
    @DisplayName("Cerrar caja con dos detalles de clave compuesta guarda el cierre y lo audita")
    void cierreConAuditoriaActivaGuardaLosDosDetallesYLaAuditoria() throws Exception {
        Long idSesion = abrirCaja(new BigDecimal("500.00"));
        registrarEgreso(idSesion, new BigDecimal("200.00"));

        mockMvc.perform(post("/api/caja/sesiones/{id_sesion}/cierre", idSesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CerrarCajaDTO(
                                new BigDecimal("300.00"), BigDecimal.ZERO, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADA"))
                .andExpect(jsonPath("$.totales.totalEsperado").value(300.00))
                .andExpect(jsonPath("$.totales.totalDeclarado").value(300.00));

        assertThat(filas("SELECT COUNT(*) FROM cierre_caja_detalle WHERE id_sesion = ?", idSesion))
                .isEqualTo(2);
        assertThat(filas("SELECT COUNT(*) FROM cierre_caja_detalle "
                + "WHERE id_sesion = ? AND medio_pago = 'EFECTIVO'", idSesion)).isEqualTo(1);
        assertThat(filas("SELECT COUNT(*) FROM cierre_caja_detalle "
                + "WHERE id_sesion = ? AND medio_pago = 'TRANSFERENCIA'", idSesion)).isEqualTo(1);

        assertThat(filas("SELECT COUNT(*) FROM auditoria WHERE accion = 'ALTA' "
                + "AND tabla = 'CierreCajaDetalle' AND id_usuario = ?", ID_ADMIN)).isEqualTo(2);
        assertThat(filas("SELECT COUNT(*) FROM auditoria WHERE accion = 'MODIFICACION' "
                + "AND tabla = 'SesionCaja' AND id_registro = ? AND id_usuario = ?",
                idSesion, ID_ADMIN)).isEqualTo(1);
    }

    @Test
    @DisplayName("Un fallo al escribir la auditoría no revierte ni rompe el cierre de caja")
    void falloDeAuditoriaNoRevierteElCierre() throws Exception {
        Long idSesion = abrirCaja(new BigDecimal("500.00"));
        registrarEgreso(idSesion, new BigDecimal("200.00"));

        jdbcTemplate.execute("CREATE FUNCTION fallar_auditoria() RETURNS trigger AS $$ "
                + "BEGIN RAISE EXCEPTION 'fallo inducido de auditoria'; END; $$ LANGUAGE plpgsql");
        jdbcTemplate.execute("CREATE TRIGGER fallar_auditoria_trigger BEFORE INSERT ON auditoria "
                + "FOR EACH ROW EXECUTE FUNCTION fallar_auditoria()");
        try {
            mockMvc.perform(post("/api/caja/sesiones/{id_sesion}/cierre", idSesion)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new CerrarCajaDTO(
                                    new BigDecimal("300.00"), BigDecimal.ZERO, null))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("CERRADA"));
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS fallar_auditoria_trigger ON auditoria");
        }

        assertThat(filas("SELECT COUNT(*) FROM cierre_caja_detalle WHERE id_sesion = ?", idSesion))
                .isEqualTo(2);
        assertThat(filas("SELECT COUNT(*) FROM sesion_caja WHERE id_sesion = ? AND estado = 'CERRADA'",
                idSesion)).isEqualTo(1);
    }

    @Test
    @DisplayName("Corregir un cierre recalcula los detalles y registra CORRECCION_CAJA con valores anteriores y nuevos")
    void correccionDeCierreAuditaValorAnteriorYNuevo() throws Exception {
        Long idSesion = abrirCaja(new BigDecimal("500.00"));
        registrarEgreso(idSesion, new BigDecimal("200.00"));

        mockMvc.perform(post("/api/caja/sesiones/{id_sesion}/cierre", idSesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CerrarCajaDTO(
                                new BigDecimal("250.00"), BigDecimal.ZERO, "Faltaron $50"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_REVISION"));

        mockMvc.perform(post("/api/caja/sesiones/{id_sesion}/correccion", idSesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CorreccionCierreDTO(
                                new BigDecimal("300.00"),
                                BigDecimal.ZERO,
                                "Recounto con supervisor",
                                "Se encontraron $50 en el cajón"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.corregida").value(true))
                .andExpect(jsonPath("$.motivoCorrecion").value("Se encontraron $50 en el cajón"))
                .andExpect(jsonPath("$.totales.diferencia").value(0.00));

        assertThat(filas("SELECT COUNT(*) FROM cierre_caja_detalle WHERE id_sesion = ? "
                + "AND medio_pago = 'EFECTIVO' AND total_declarado = 300.00 "
                + "AND diferencia = 0.00", idSesion)).isEqualTo(1);
        assertThat(filas("SELECT COUNT(*) FROM sesion_caja WHERE id_sesion = ? "
                + "AND corregida = true AND id_usuario_correcion = ?",
                idSesion, ID_ADMIN)).isEqualTo(1);
        assertThat(filas("SELECT COUNT(*) FROM auditoria WHERE accion = 'CORRECCION_CAJA' "
                + "AND tabla = 'Sesion_Caja' AND id_registro = ? AND id_usuario = ?",
                idSesion, ID_ADMIN)).isEqualTo(1);

        String cambios = jdbcTemplate.queryForObject(
                "SELECT cambios::text FROM auditoria WHERE accion = 'CORRECCION_CAJA' "
                        + "AND tabla = 'Sesion_Caja' AND id_registro = ?",
                String.class, idSesion);
        assertThat(cambios)
                .contains("declarado_efectivo")
                .contains("250.00")
                .contains("300.00")
                .contains("Faltaron $50")
                .contains("Recounto con supervisor");
    }

    private Long abrirCaja(BigDecimal montoInicial) throws Exception {
        String respuesta = mockMvc.perform(post("/api/caja/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AbrirCajaDTO(montoInicial, "Fondo inicial de prueba"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ABIERTA"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(respuesta).get("id_sesion").asLong();
    }

    private void registrarEgreso(Long idSesion, BigDecimal monto) throws Exception {
        mockMvc.perform(post("/api/caja/sesiones/{id_sesion}/movimientos", idSesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MovimientoCajaCreateDTO(
                                ConceptoMovimientoCaja.RETIRO, MedioPago.EFECTIVO, monto,
                                "Retiro de prueba", null))))
                .andExpect(status().isCreated());
    }

    private int filas(String sql, Object... argumentos) {
        return jdbcTemplate.queryForObject(sql, Integer.class, argumentos);
    }
}
