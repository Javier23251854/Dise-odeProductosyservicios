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
import pe.edu.utp.microcreditos.controller.NotificacionController;
import pe.edu.utp.microcreditos.model.enums.EstadoNotificacion;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;
import pe.edu.utp.microcreditos.record.NotificacionRequest;
import pe.edu.utp.microcreditos.record.NotificacionResponse;
import pe.edu.utp.microcreditos.service.NotificacionService;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class NotificacionControllerTest {

    @Mock
    private NotificacionService notificacionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new NotificacionController(notificacionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void enviarNotificacion_conDatosValidos_retorna201() throws Exception {
        NotificacionResponse response = new NotificacionResponse();
        response.setIdNotificacion(1L);
        response.setFechaNotificacion(LocalDate.of(2026, Month.JULY, 13));
        response.setTipoNotificacion(TipoNotificacion.RECORDATORIO);
        response.setMensaje("Su cuota vence pronto");
        response.setEstadoNotificacion(EstadoNotificacion.ENVIADA);
        response.setNombreCliente("Juan Perez");
        response.setNumeroCuota(1);

        when(notificacionService.enviarNotificacion(any(NotificacionRequest.class)))
                .thenReturn(response);

        String json = """
                {
                  "idCliente": 1,
                  "idCuota": 1,
                  "tipoNotificacion": "RECORDATORIO",
                  "mensaje": "Su cuota vence pronto"
                }
                """;

        mockMvc.perform(post("/api/notificaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idNotificacion").value(1))
                .andExpect(jsonPath("$.tipoNotificacion").value("RECORDATORIO"))
                .andExpect(jsonPath("$.estadoNotificacion").value("ENVIADA"));
    }

    @Test
    void enviarNotificacion_conDatosInvalidos_retorna400() throws Exception {
        String json = """
                {
                  "idCliente": 0,
                  "idCuota": null,
                  "tipoNotificacion": null,
                  "mensaje": ""
                }
                """;

        mockMvc.perform(post("/api/notificaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.idCliente").exists())
                .andExpect(jsonPath("$.errors.idCuota").exists())
                .andExpect(jsonPath("$.errors.tipoNotificacion").exists())
                .andExpect(jsonPath("$.errors.mensaje").exists());

        verifyNoInteractions(notificacionService);
    }

    @Test
    void ejecutarSchedulerManual_retorna200EInvocaServicio() throws Exception {
        mockMvc.perform(post("/api/notificaciones/ejecutar-scheduler"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje")
                        .value("Scheduler ejecutado manualmente correctamente"));

        verify(notificacionService).ejecutarSchedulerManual();
    }

    @Test
    void listarPorEstado_retornaLista() throws Exception {
        NotificacionResponse response = new NotificacionResponse();
        response.setIdNotificacion(1L);
        response.setEstadoNotificacion(EstadoNotificacion.ENVIADA);

        when(notificacionService.listarPorEstado("ENVIADA"))
                .thenReturn(List.of(response));

        mockMvc.perform(get("/api/notificaciones")
                        .param("estado", "ENVIADA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idNotificacion").value(1))
                .andExpect(jsonPath("$[0].estadoNotificacion").value("ENVIADA"));
    }
}
