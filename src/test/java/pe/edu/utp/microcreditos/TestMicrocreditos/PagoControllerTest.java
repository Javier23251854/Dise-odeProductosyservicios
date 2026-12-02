package pe.edu.utp.microcreditos.TestMicrocreditos;

import java.time.Month;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.utp.microcreditos.config.GlobalExceptionHandler;
import pe.edu.utp.microcreditos.controller.PagoController;
import pe.edu.utp.microcreditos.record.PagoRequest;
import pe.edu.utp.microcreditos.record.PagoResponse;
import pe.edu.utp.microcreditos.service.PagoService;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PagoControllerTest {

    @Mock
    private PagoService pagoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PagoController(pagoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void registrarPago_conDatosValidos_retorna201() throws Exception {
        PagoResponse response = new PagoResponse();
        response.setIdPago(1L);
        response.setFechaPago(LocalDate.of(2026, Month.JULY, 13));
        response.setMontoPagado(500.0);
        response.setMedioPago("EFECTIVO");
        response.setNumeroOperacion("PAG-001");
        response.setIdCuota(1L);
        response.setEstadoCuota("PAGO_PARCIAL");

        when(pagoService.registrarPago(any(PagoRequest.class))).thenReturn(response);

        String json = """
                {
                  "idCuota": 1,
                  "montoPagado": 500.0,
                  "medioPago": "EFECTIVO",
                  "numeroOperacion": "PAG-001",
                  "observacion": "Pago parcial"
                }
                """;

        mockMvc.perform(post("/api/pagos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idPago").value(1))
                .andExpect(jsonPath("$.montoPagado").value(500.0))
                .andExpect(jsonPath("$.estadoCuota").value("PAGO_PARCIAL"));
    }

    @Test
    void listarPagosPorCuota_retorna200() throws Exception {
        PagoResponse response = new PagoResponse();
        response.setIdPago(1L);
        response.setIdCuota(5L);
        response.setMontoPagado(200.0);

        when(pagoService.listarPagosPorCuota(5L)).thenReturn(List.of(response));

        mockMvc.perform(get("/api/pagos/cuota/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idPago").value(1))
                .andExpect(jsonPath("$[0].idCuota").value(5));
    }

    @Test
    void listarPagosPorFechas_conFormatoInvalido_retorna400() throws Exception {
        mockMvc.perform(get("/api/pagos/fechas")
                        .param("fechaInicio", "fecha-invalida")
                        .param("fechaFin", "2026-07-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("TYPE_MISMATCH"))
                .andExpect(jsonPath("$.errors.fechaInicio").exists());
    }

    @Test
    void listarPagosPorFechas_conFechasValidas_invocaServicio() throws Exception {
        LocalDate inicio = LocalDate.of(2026, Month.JULY, 1);
        LocalDate fin = LocalDate.of(2026, Month.JULY, 31);

        when(pagoService.listarPagosPorRangoFechas(inicio, fin))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/pagos/fechas")
                        .param("fechaInicio", "2026-07-01")
                        .param("fechaFin", "2026-07-31"))
                .andExpect(status().isOk());

        verify(pagoService).listarPagosPorRangoFechas(inicio, fin);
    }
}
