package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class BaselineWebSecurityTest {
    @Autowired WebApplicationContext context;
    @Test
    void cobranzaNoPuedeEjecutarProcesoMasivoPorLaWeb() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(post("/app/moras/actualizar").with(user("cobranza").roles("COBRANZA")).with(csrf()))
                .andExpect(status().isForbidden());
    }
    @Test
    void rutaInexistenteResponde404() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/ruta-inexistente").with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }
    @Test
    void metodoIncorrectoResponde405ConAllow() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/creditos/1/desembolso").with(user("admin").roles("ADMIN")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "PATCH"));
    }
}
