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
import pe.edu.utp.microcreditos.controller.CreditoController;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.service.CreditoService;

import java.time.LocalDate;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CreditoControllerTest {

    @Mock
    private CreditoService creditoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new CreditoController(creditoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void generarCredito_retorna200() throws Exception {
        CreditoResponse response = new CreditoResponse();
        response.setIdCredito(1L);
        response.setNumeroCredito("CRE-00001");
        response.setFechaAprobacion(LocalDate.of(2026, Month.JULY, 13));
        response.setMontoAprobado(5000.0);
        response.setSaldoCapital(5000.0);
        response.setEstadoCredito("APROBADO");

        when(creditoService.generarCredito(10L)).thenReturn(response);

        mockMvc.perform(post("/api/creditos/solicitud/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCredito").value(1))
                .andExpect(jsonPath("$.numeroCredito").value("CRE-00001"))
                .andExpect(jsonPath("$.estadoCredito").value("APROBADO"));
    }

    @Test
    void desembolsarCredito_conRequestInvalido_retorna400() throws Exception {
        String json = """
                {
                  "idCuenta": 0,
                  "medioDesembolso": "",
                  "numeroOperacion": ""
                }
                """;

        mockMvc.perform(patch("/api/creditos/1/desembolso")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.idCuenta").exists())
                .andExpect(jsonPath("$.errors.medioDesembolso").exists())
                .andExpect(jsonPath("$.errors.numeroOperacion").exists());

        verifyNoInteractions(creditoService);
    }

    @Test
    void obtenerCredito_inexistente_retorna404() throws Exception {
        when(creditoService.obtenerCreditoPorId(99L))
                .thenThrow(new RecursoNoEncontradoException("Crédito", 99L));

        mockMvc.perform(get("/api/creditos/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"));
    }
}
