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
import pe.edu.utp.microcreditos.controller.SolicitudCreditoController;
import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;
import pe.edu.utp.microcreditos.record.SolicitudCreditoResponse;
import pe.edu.utp.microcreditos.service.SolicitudCreditoService;

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SolicitudCreditoControllerTest {

    @Mock
    private SolicitudCreditoService solicitudCreditoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SolicitudCreditoController(solicitudCreditoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void registrarSolicitud_conDatosValidos_retorna200() throws Exception {
        SolicitudCreditoResponse response = new SolicitudCreditoResponse();
        response.setIdSolicitud(10L);
        response.setFechaSolicitud(LocalDate.of(2026, Month.JULY, 13));
        response.setMontoSolicitado(5000.0);
        response.setPlazoMeses(12);
        response.setEstadoSolicitud("PENDIENTE");
        response.setNombreCliente("Juan Perez");

        when(solicitudCreditoService.registrarSolicitud(any(SolicitudCreditoRequest.class)))
                .thenReturn(response);

        String json = """
                {
                  "idCliente": 1,
                  "idTipoCredito": 2,
                  "idSede": 1,
                  "montoSolicitado": 5000.0,
                  "plazoMeses": 12,
                  "motivo": "Compra de equipo"
                }
                """;

        mockMvc.perform(post("/api/solicitudes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idSolicitud").value(10))
                .andExpect(jsonPath("$.montoSolicitado").value(5000.0))
                .andExpect(jsonPath("$.estadoSolicitud").value("PENDIENTE"));
    }

    @Test
    void registrarSolicitud_conDatosInvalidos_retorna400() throws Exception {
        String json = """
                {
                  "idCliente": 0,
                  "idTipoCredito": null,
                  "idSede": -1,
                  "montoSolicitado": 0,
                  "plazoMeses": 0,
                  "motivo": ""
                }
                """;

        mockMvc.perform(post("/api/solicitudes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.idCliente").exists())
                .andExpect(jsonPath("$.errors.idTipoCredito").exists())
                .andExpect(jsonPath("$.errors.idSede").exists())
                .andExpect(jsonPath("$.errors.montoSolicitado").exists())
                .andExpect(jsonPath("$.errors.plazoMeses").exists())
                .andExpect(jsonPath("$.errors.motivo").exists());

        verifyNoInteractions(solicitudCreditoService);
    }

    @Test
    void listarSinParametroEstado_retorna400() throws Exception {
        mockMvc.perform(get("/api/solicitudes"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MISSING_PARAMETER"))
                .andExpect(jsonPath("$.errors.estado").exists());

        verifyNoInteractions(solicitudCreditoService);
    }
}
