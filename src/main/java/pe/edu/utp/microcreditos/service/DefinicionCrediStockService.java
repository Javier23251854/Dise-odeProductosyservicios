package pe.edu.utp.microcreditos.service;

import java.io.IOException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Especificaciones de simulación empaquetadas con la versión del software. */
@Service
public class DefinicionCrediStockService {
    private final JsonNode producto;
    private final JsonNode estados;
    private final JsonNode aceptacion;

    public DefinicionCrediStockService(JsonMapper mapper) {
        producto = cargar(mapper, "producto-v1.json");
        estados = cargar(mapper, "estados-v1.json");
        aceptacion = cargar(mapper, "aceptacion-v1.json");
        exigirTexto(producto, "estado", "SIMULACION");
        exigirFalso(producto, "aprobadaPorEntidad");
        exigirFalso(producto, "activaEnFlujoLegado");
        exigirFalso(estados, "ejecutaTransiciones");
        exigirFalso(estados, "activaEnFlujoLegado");
        exigirFalso(aceptacion, "ejecutadosPorEsteCatalogo");
        exigirLista(producto, "reglas");
        exigirLista(producto, "decisionesPendientes");
        exigirLista(estados, "maquinas");
        exigirLista(aceptacion, "criterios");
    }

    public JsonNode producto() { return producto.deepCopy(); }
    public JsonNode estados() { return estados.deepCopy(); }
    public JsonNode aceptacion() { return aceptacion.deepCopy(); }

    private static JsonNode cargar(JsonMapper mapper, String nombre) {
        try (var input = new ClassPathResource("credistock/definiciones/" + nombre).getInputStream()) {
            JsonNode documento = mapper.readTree(input);
            if (documento == null || !documento.isObject()
                    || !documento.path("id").isString()
                    || documento.path("id").asString().isBlank()
                    || !documento.path("version").isIntegralNumber()
                    || documento.path("version").asInt() != 1) {
                throw new IllegalStateException("Definición CrediStock inválida: " + nombre);
            }
            return documento;
        } catch (IOException | tools.jackson.core.JacksonException ex) {
            throw new IllegalStateException("No se pudo cargar la definición CrediStock: " + nombre, ex);
        }
    }

    private static void exigirFalso(JsonNode documento, String campo) {
        if (!documento.path(campo).isBoolean() || documento.path(campo).asBoolean()) {
            throw new IllegalStateException("El catálogo de simulación no admite activar: " + campo);
        }
    }

    private static void exigirTexto(JsonNode documento, String campo, String valor) {
        if (!valor.equals(documento.path(campo).asString())) {
            throw new IllegalStateException("Estado inválido en definición CrediStock: " + campo);
        }
    }

    private static void exigirLista(JsonNode documento, String campo) {
        if (!documento.path(campo).isArray() || documento.path(campo).isEmpty()) {
            throw new IllegalStateException("Falta contenido en definición CrediStock: " + campo);
        }
    }
}
