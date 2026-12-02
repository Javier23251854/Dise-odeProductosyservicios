package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request
        .SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup
        .SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request
        .MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.view;

@SpringBootTest
class InterfazWebSecurityTest {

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
    void loginEsPublico() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"));
    }

    @Test
    void dashboardRequiereInicioDeSesion()
            throws Exception {

        mockMvc.perform(get("/app"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void cajaPuedeAbrirPagos() throws Exception {
        mockMvc.perform(
                        get("/app/pagos")
                                .with(user("caja")
                                        .roles("CAJA"))
                )
                .andExpect(status().isOk())
                .andExpect(view().name("pagos"));
    }

    @Test
    void cajaNoPuedeAbrirClientes()
            throws Exception {

        mockMvc.perform(
                        get("/app/clientes")
                                .with(user("caja")
                                        .roles("CAJA"))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void cobranzaPuedeAbrirMoras()
            throws Exception {

        mockMvc.perform(
                        get("/app/moras")
                                .with(user("cobranza")
                                        .roles("COBRANZA"))
                )
                .andExpect(status().isOk())
                .andExpect(view().name("moras"));
    }

    @Test
    void cssEsPublico() throws Exception {
        mockMvc.perform(get("/css/app.css"))
                .andExpect(status().isOk());
    }
}
