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
import pe.edu.utp.microcreditos.controller.CronogramaPagoController;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.record.CronogramaResponse;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.service.CronogramaPagoService;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CronogramaPagoControllerTest {

    @Mock
    private CronogramaPagoService cronogramaPagoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new CronogramaPagoController(cronogramaPagoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void generarCronograma_retorna201() throws Exception {
        CronogramaResponse response = new CronogramaResponse();
        response.setIdCronograma(1L);
        response.setNumeroCuotas(12);
        response.setFechaPrimerVencimiento(LocalDate.of(2026, Month.AUGUST, 13));
        response.setMontoTotalProgramado(5600.0);
        response.setEstadoCronograma("GENERADO");

        when(cronogramaPagoService.generarCronograma(1L)).thenReturn(response);

        mockMvc.perform(post("/api/cronogramas/credito/1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idCronograma").value(1))
                .andExpect(jsonPath("$.numeroCuotas").value(12))
                .andExpect(jsonPath("$.montoTotalProgramado").value(5600.0));
    }

    @Test
    void listarCuotas_retorna200YLista() throws Exception {
        CuotaResponse cuota = new CuotaResponse();
        cuota.setIdCuota(1L);
        cuota.setNumeroCuota(1);
        cuota.setSaldoPendiente(466.67);
        cuota.setEstadoCuota("PENDIENTE");

        when(cronogramaPagoService.listarCuotasPorCredito(1L))
                .thenReturn(List.of(cuota));

        mockMvc.perform(get("/api/cronogramas/credito/1/cuotas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idCuota").value(1))
                .andExpect(jsonPath("$[0].numeroCuota").value(1))
                .andExpect(jsonPath("$[0].estadoCuota").value("PENDIENTE"));
    }

    @Test
    void generarCronograma_duplicado_retorna422() throws Exception {
        when(cronogramaPagoService.generarCronograma(1L))
                .thenThrow(new ReglaNegocioException("El crédito ya tiene un cronograma vigente"));

        mockMvc.perform(post("/api/cronogramas/credito/1"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("BUSINESS_RULE_VIOLATION"));
    }
}
