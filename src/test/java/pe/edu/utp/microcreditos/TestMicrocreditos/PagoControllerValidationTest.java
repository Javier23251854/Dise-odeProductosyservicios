package pe.edu.utp.microcreditos.TestMicrocreditos;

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
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.service.PagoService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PagoControllerValidationTest {

    @Mock
    private PagoService pagoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        PagoController controller = new PagoController(pagoService);
        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void registrarPago_conCamposInvalidos_retorna400YErroresPorCampo() throws Exception {
        String json = """
                {
                  "idCuota": null,
                  "montoPagado": -10,
                  "medioPago": "",
                  "numeroOperacion": ""
                }
                """;

        mockMvc.perform(post("/api/pagos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Los datos enviados no son válidos"))
                .andExpect(jsonPath("$.path").value("/api/pagos"))
                .andExpect(jsonPath("$.errors.idCuota").exists())
                .andExpect(jsonPath("$.errors.montoPagado").exists())
                .andExpect(jsonPath("$.errors.medioPago").exists())
                .andExpect(jsonPath("$.errors.numeroOperacion").exists());

        verifyNoInteractions(pagoService);
    }

    @Test
    void registrarPago_conJsonMalformado_retorna400() throws Exception {
        mockMvc.perform(post("/api/pagos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idCuota\": 1,"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_JSON"))
                .andExpect(jsonPath("$.path").value("/api/pagos"));

        verifyNoInteractions(pagoService);
    }

    @Test
    void registrarPago_cuandoServicioViolaRegla_retorna422() throws Exception {
        when(pagoService.registrarPago(any()))
                .thenThrow(new ReglaNegocioException("El pago supera el saldo pendiente"));

        String json = """
                {
                  "idCuota": 1,
                  "montoPagado": 100.00,
                  "medioPago": "EFECTIVO",
                  "numeroOperacion": "PAG-001",
                  "observacion": "Pago de prueba"
                }
                """;

        mockMvc.perform(post("/api/pagos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("El pago supera el saldo pendiente"));
    }
}

