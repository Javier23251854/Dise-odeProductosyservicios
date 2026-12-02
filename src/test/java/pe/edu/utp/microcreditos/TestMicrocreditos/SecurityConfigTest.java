package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SecurityConfigTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void solicitudSinCredencialesRetorna401() throws Exception {
        mockMvc.perform(get("/api/sedes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error")
                        .value("UNAUTHORIZED"));
    }

    @Test
    void usuarioAutenticadoPuedeObtenerTokenCsrf()
            throws Exception {

        mockMvc.perform(
                        get("/api/security/csrf")
                                .with(httpBasic(
                                        "caja",
                                        "Caja123!"
                                ))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName")
                        .isNotEmpty())
                .andExpect(jsonPath("$.parameterName")
                        .value("_csrf"))
                .andExpect(jsonPath("$.token")
                        .isNotEmpty());
    }

    @Test
    void operacionDeEscrituraSinCsrfRetorna403()
            throws Exception {

        mockMvc.perform(
                        post("/api/pagos")
                                .with(httpBasic(
                                        "caja",
                                        "Caja123!"
                                ))
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("{}")
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("ACCESS_DENIED"));
    }

    @Test
    void usuarioCajaPuedeConsultarCatalogos()
            throws Exception {

        mockMvc.perform(
                        get("/api/sedes")
                                .with(httpBasic(
                                        "caja",
                                        "Caja123!"
                                ))
                )
                .andExpect(status().isOk());
    }

    @Test
    void usuarioCajaPuedeLlegarAlControladorDePagos()
            throws Exception {

        mockMvc.perform(
                        post("/api/pagos")
                                .with(httpBasic(
                                        "caja",
                                        "Caja123!"
                                ))
                                .with(csrf())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("{}")
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void analistaNoPuedeRegistrarPagos()
            throws Exception {

        mockMvc.perform(
                        post("/api/pagos")
                                .with(httpBasic(
                                        "analista",
                                        "Analista123!"
                                ))
                                .with(csrf())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("{}")
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("ACCESS_DENIED"));
    }

    @Test
    void cobranzaNoPuedeEjecutarSchedulerManual()
            throws Exception {

        mockMvc.perform(
                        post(
                                "/api/notificaciones/"
                                        + "ejecutar-scheduler"
                        )
                                .with(httpBasic(
                                        "cobranza",
                                        "Cobranza123!"
                                ))
                                .with(csrf())
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("ACCESS_DENIED"));
    }

    @Test
    void administradorPuedeEjecutarSchedulerManual()
            throws Exception {

        mockMvc.perform(
                        post(
                                "/api/notificaciones/"
                                        + "ejecutar-scheduler"
                        )
                                .with(httpBasic(
                                        "admin",
                                        "Admin123!"
                                ))
                                .with(csrf())
                )
                .andExpect(status().isOk());
    }

    @Test
    void cajaNoPuedeConsultarDatosPersonalesDelCliente()
            throws Exception {

        mockMvc.perform(
                        get("/api/clientes/1")
                                .with(httpBasic(
                                        "caja",
                                        "Caja123!"
                                ))
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("ACCESS_DENIED"));
    }
}