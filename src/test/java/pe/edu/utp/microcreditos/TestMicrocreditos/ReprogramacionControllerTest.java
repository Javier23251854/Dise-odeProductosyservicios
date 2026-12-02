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
import pe.edu.utp.microcreditos.controller.ReprogramacionController;
import pe.edu.utp.microcreditos.record.ReprogramacionRequest;
import pe.edu.utp.microcreditos.record.ReprogramacionResponse;
import pe.edu.utp.microcreditos.service.ReprogramacionService;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ReprogramacionControllerTest {

    @Mock
    private ReprogramacionService reprogramacionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ReprogramacionController(reprogramacionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void solicitarReprogramacion_conDatosValidos_retorna201() throws Exception {
        ReprogramacionResponse response = new ReprogramacionResponse();
        response.setIdReprogramacion(1L);
        response.setFechaSolicitud(LocalDate.of(2026, Month.JULY, 13));
        response.setMotivo("Reducción temporal de ingresos");
        response.setNuevoPlazoMeses(24);
        response.setEstadoReprogramacion("SOLICITADA");

        when(reprogramacionService.solicitarReprogramacion(any(ReprogramacionRequest.class)))
                .thenReturn(response);

        String json = """
                {
                  "idCredito": 1,
                  "motivo": "Reducción temporal de ingresos",
                  "nuevoPlazoMeses": 24
                }
                """;

        mockMvc.perform(post("/api/reprogramaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idReprogramacion").value(1))
                .andExpect(jsonPath("$.nuevoPlazoMeses").value(24))
                .andExpect(jsonPath("$.estadoReprogramacion").value("SOLICITADA"));
    }

    @Test
    void solicitarReprogramacion_conDatosInvalidos_retorna400() throws Exception {
        String json = """
                {
                  "idCredito": 0,
                  "motivo": "",
                  "nuevoPlazoMeses": 0
                }
                """;

        mockMvc.perform(post("/api/reprogramaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.idCredito").exists())
                .andExpect(jsonPath("$.errors.motivo").exists())
                .andExpect(jsonPath("$.errors.nuevoPlazoMeses").exists());

        verifyNoInteractions(reprogramacionService);
    }

    @Test
    void aprobarReprogramacion_retorna200() throws Exception {
        ReprogramacionResponse response = new ReprogramacionResponse();
        response.setIdReprogramacion(1L);
        response.setEstadoReprogramacion("APROBADA");

        when(reprogramacionService.aprobarReprogramacion(1L)).thenReturn(response);

        mockMvc.perform(patch("/api/reprogramaciones/1/aprobar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoReprogramacion").value("APROBADA"));
    }

    @Test
    void listarSinEstado_retorna400() throws Exception {
        mockMvc.perform(get("/api/reprogramaciones"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MISSING_PARAMETER"))
                .andExpect(jsonPath("$.errors.estado").exists());
    }

    @Test
    void listarPorEstado_retornaLista() throws Exception {
        ReprogramacionResponse response = new ReprogramacionResponse();
        response.setIdReprogramacion(1L);
        response.setEstadoReprogramacion("SOLICITADA");

        when(reprogramacionService.listarPorEstado("SOLICITADA"))
                .thenReturn(List.of(response));

        mockMvc.perform(get("/api/reprogramaciones")
                        .param("estado", "SOLICITADA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idReprogramacion").value(1));
    }
}
