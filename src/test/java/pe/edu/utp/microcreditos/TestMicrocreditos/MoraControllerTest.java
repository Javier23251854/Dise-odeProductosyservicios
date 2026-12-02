package pe.edu.utp.microcreditos.TestMicrocreditos;

import java.time.Month;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.utp.microcreditos.config.GlobalExceptionHandler;
import pe.edu.utp.microcreditos.controller.MoraController;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.record.MoraResponse;
import pe.edu.utp.microcreditos.service.MoraService;

import java.time.LocalDate;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MoraControllerTest {

    @Mock
    private MoraService moraService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new MoraController(moraService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void calcularMora_retorna200() throws Exception {
        MoraResponse response = new MoraResponse();
        response.setIdMora(1L);
        response.setMontoMora(25.50);
        response.setDiasAtraso(5);
        response.setFechaCalculo(LocalDate.of(2026, Month.JULY, 13));
        response.setIdCuota(3L);
        response.setEstadoCuota("VENCIDA");

        when(moraService.calcularMoraDeCuota(3L)).thenReturn(response);

        mockMvc.perform(post("/api/moras/cuota/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idMora").value(1))
                .andExpect(jsonPath("$.montoMora").value(25.50))
                .andExpect(jsonPath("$.diasAtraso").value(5));
    }

    @Test
    void actualizarMorasVencidas_retornaMensajeEInvocaServicio() throws Exception {
        mockMvc.perform(patch("/api/moras/actualizar-vencidas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje")
                        .value("Moras de cuotas vencidas actualizadas correctamente"));

        verify(moraService).actualizarMoraDeCuotasVencidas();
    }

    @Test
    void calcularMora_cuotaInexistente_retorna404() throws Exception {
        when(moraService.calcularMoraDeCuota(99L))
                .thenThrow(new RecursoNoEncontradoException("Cuota", 99L));

        mockMvc.perform(post("/api/moras/cuota/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"));
    }
}
