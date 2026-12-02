package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.DesembolsoRequest;
import pe.edu.utp.microcreditos.record.DesembolsoResponse;
import pe.edu.utp.microcreditos.service.DesembolsoService;

@RestController
@RequestMapping("/api/desembolsos")
@RequiredArgsConstructor
public class DesembolsoController {

    private final DesembolsoService desembolsoService;

    @PostMapping("/credito/{idCredito}")
    public DesembolsoResponse registrarDesembolso(@PathVariable Long idCredito,
                                                  @Valid @RequestBody DesembolsoRequest request) {
        return desembolsoService.registrarDesembolso(idCredito, request);
    }

    @GetMapping("/credito/{idCredito}")
    public DesembolsoResponse obtenerDesembolsoPorCredito(@PathVariable Long idCredito) {
        return desembolsoService.obtenerPorCredito(idCredito);
    }
}