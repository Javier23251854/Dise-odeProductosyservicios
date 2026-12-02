package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.utp.microcreditos.config.GlobalExceptionHandler;
import pe.edu.utp.microcreditos.controller.EvaluacionCreditoController;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.record.EvaluacionResponse;
import pe.edu.utp.microcreditos.service.EvaluacionCreditoService;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EvaluacionCreditoControllerTest {

    @Mock
    private EvaluacionCreditoService evaluacionCreditoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new EvaluacionCreditoController(evaluacionCreditoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void evaluarSolicitud_retorna201() throws Exception {
        EvaluacionResponse response = new EvaluacionResponse();
        response.setIdEvaluacion(1L);
        response.setCapacidadPago(2500.0);
        response.setPuntajeRiesgo(75);
        response.setCodigoAnalista("EMP-001");

        when(evaluacionCreditoService.evaluarSolicitud(5L)).thenReturn(response);

        mockMvc.perform(post("/api/evaluaciones/solicitud/5"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idEvaluacion").value(1))
                .andExpect(jsonPath("$.capacidadPago").value(2500.0))
                .andExpect(jsonPath("$.puntajeRiesgo").value(75));
    }

    @Test
    void obtenerEvaluacion_inexistente_retorna404() throws Exception {
        when(evaluacionCreditoService.obtenerEvaluacionPorSolicitud(99L))
                .thenThrow(new RecursoNoEncontradoException("Evaluación no encontrada"));

        mockMvc.perform(get("/api/evaluaciones/solicitud/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Evaluación no encontrada"));
    }

    @Test
    void registrarResultado_conReglaIncumplida_retorna422() throws Exception {
        when(evaluacionCreditoService.registrarResultadoEvaluacion(7L))
                .thenThrow(new ReglaNegocioException("Ya existe resultado para esta evaluación"));

        mockMvc.perform(post("/api/evaluaciones/solicitud/7/resultado"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("Ya existe resultado para esta evaluación"));
    }
}
