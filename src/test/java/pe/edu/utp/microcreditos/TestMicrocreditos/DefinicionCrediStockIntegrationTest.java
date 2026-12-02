package pe.edu.utp.microcreditos.TestMicrocreditos;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import pe.edu.utp.microcreditos.service.DefinicionCrediStockService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class DefinicionCrediStockIntegrationTest {
    private static final String BASE = "/api/credistock/definiciones/";
    @Autowired WebApplicationContext context;
    @Autowired DefinicionCrediStockService service;
    private MockMvc mvc;

    @BeforeEach void configurar() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @ParameterizedTest @ValueSource(strings = {"producto", "estados", "aceptacion"})
    void requiereAutenticacion(String catalogo) throws Exception {
        mvc.perform(get(BASE + catalogo)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest @ValueSource(strings = {"ADMIN", "ANALISTA"})
    void rolesDeRevisionPuedenConsultarSinActivarNegocio(String rol) throws Exception {
        mvc.perform(get(BASE + "producto").with(user("revision").roles(rol)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SIMULACION"))
                .andExpect(jsonPath("$.aprobadaPorEntidad").value(false))
                .andExpect(jsonPath("$.activaEnFlujoLegado").value(false));
        mvc.perform(get(BASE + "estados").with(user("revision").roles(rol)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ejecutaTransiciones").value(false));
        mvc.perform(get(BASE + "aceptacion").with(user("revision").roles(rol)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ejecutadosPorEsteCatalogo").value(false));
    }

    @ParameterizedTest @ValueSource(strings = {"CAJA", "COBRANZA"})
    void otrosRolesNoPuedenLeer(String rol) throws Exception {
        for (String catalogo : new String[]{"producto", "estados", "aceptacion"}) {
            mvc.perform(get(BASE + catalogo).with(user("otro").roles(rol)))
                    .andExpect(status().isForbidden());
        }
    }

    @ParameterizedTest @ValueSource(strings = {"producto", "estados", "aceptacion"})
    void noHayMutacionAunqueAdminTengaCsrf(String catalogo) throws Exception {
        mvc.perform(post(BASE + catalogo).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(patch(BASE + catalogo).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test void copiasDevueltasNoModificanCatalogoCompartido() {
        ObjectNode copia = (ObjectNode) service.producto();
        copia.put("aprobadaPorEntidad", true);
        ((ObjectNode) copia.path("reglas").get(0)).put("estado", "APROBADA");
        assertFalse(service.producto().path("aprobadaPorEntidad").asBoolean());
        assertEquals("PROPUESTA_PARA_VALIDACION", service.producto().path("reglas").get(0).path("estado").asString());
    }

    @Test void referenciasDeReglasTienenDestinoYLosCriteriosNoSeDeclaranEjecutados() {
        JsonNode producto = service.producto();
        Set<String> decisiones = ids(producto.path("decisionesPendientes"));
        Set<String> fuentes = ids(producto.path("fuentes"));
        Set<String> reglas = ids(producto.path("reglas"));
        Set<String> criterios = ids(service.aceptacion().path("criterios"));
        for (JsonNode regla : producto.path("reglas")) {
            referencias(regla.path("decisiones"), decisiones);
            referencias(regla.path("fuentes"), fuentes);
            referencias(regla.path("criterios"), criterios);
            assertTrue(regla.path("evidenciaAprobacion").isNull());
        }
        for (JsonNode criterio : service.aceptacion().path("criterios")) {
            referencias(criterio.path("reglas"), reglas);
            assertTrue(Set.of("PENDIENTE_IMPLEMENTACION", "PARCIAL_B01").contains(criterio.path("estado").asString()));
        }
    }

    @Test void especificacionNoPermiteReenviarUnPagoDesconocidoNiAprobarPorProveedor() {
        Set<String> actores = new HashSet<>();
        for (JsonNode actor : service.estados().path("actores")) actores.add(actor.asString());
        for (JsonNode maquina : service.estados().path("maquinas")) {
            Set<String> estados = new HashSet<>();
            for (JsonNode estado : maquina.path("estados")) estados.add(estado.asString());
            Set<String> comandos = new HashSet<>();
            for (JsonNode transicion : maquina.path("transiciones")) {
                String desde = transicion.path("desde").asString();
                String comando = transicion.path("comando").asString();
                assertTrue(estados.contains(desde));
                assertTrue(estados.contains(transicion.path("hacia").asString()));
                assertTrue(actores.contains(transicion.path("actorResponsable").asString()));
                assertTrue(comandos.add(desde + ":" + comando));
                assertFalse(transicion.path("precondiciones").isEmpty());
                if (maquina.path("id").asString().equals("INSTRUCCION_PAGO") && desde.equals("RESULTADO_DESCONOCIDO")) {
                    assertNotEquals("ENVIAR", comando);
                }
                if (maquina.path("id").asString().equals("SOLICITUD") && comando.equals("APROBAR")) {
                    assertEquals("ENTIDAD", transicion.path("actorResponsable").asString());
                }
            }
        }
    }

    private static Set<String> ids(JsonNode nodos) {
        Set<String> resultado = new HashSet<>();
        for (JsonNode nodo : nodos) assertTrue(resultado.add(nodo.path("id").asString()), "ID duplicado");
        return resultado;
    }
    private static void referencias(JsonNode referencias, Set<String> destinos) {
        for (JsonNode referencia : referencias) assertTrue(destinos.contains(referencia.asString()), referencia.asString());
    }
}
