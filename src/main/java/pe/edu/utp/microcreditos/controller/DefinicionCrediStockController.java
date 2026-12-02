package pe.edu.utp.microcreditos.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.utp.microcreditos.service.DefinicionCrediStockService;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping(value = "/api/credistock/definiciones", produces = MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasAnyRole('ADMIN', 'ANALISTA')")
@Tag(name = "CrediStock: definiciones", description = "Bloque 2: consulta de especificaciones. No aprueba productos ni ejecuta operaciones financieras.")
public class DefinicionCrediStockController {
    private final DefinicionCrediStockService service;

    public DefinicionCrediStockController(DefinicionCrediStockService service) {
        this.service = service;
    }

    @GetMapping("/producto")
    @Operation(summary = "Consultar producto simulado, reglas y decisiones pendientes")
    public JsonNode producto() { return service.producto(); }

    @GetMapping("/estados")
    @Operation(summary = "Consultar estados y requisitos de transición; no los ejecuta")
    public JsonNode estados() { return service.estados(); }

    @GetMapping("/aceptacion")
    @Operation(summary = "Consultar escenarios de aceptación y avance declarado")
    public JsonNode aceptacion() { return service.aceptacion(); }
}
