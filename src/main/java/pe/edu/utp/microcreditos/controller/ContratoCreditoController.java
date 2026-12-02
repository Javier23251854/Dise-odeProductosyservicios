package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.ContratoCreditoRequest;
import pe.edu.utp.microcreditos.record.ContratoCreditoResponse;
import pe.edu.utp.microcreditos.service.ContratoCreditoService;

@RestController
@RequestMapping("/api/contratos")
@RequiredArgsConstructor
public class ContratoCreditoController {

    private final ContratoCreditoService contratoCreditoService;

    @PostMapping("/credito/{idCredito}")
    public ContratoCreditoResponse generarContrato(@PathVariable Long idCredito,
                                                   @Valid @RequestBody ContratoCreditoRequest request) {
        return contratoCreditoService.generarContrato(idCredito, request);
    }

    @GetMapping("/credito/{idCredito}")
    public ContratoCreditoResponse obtenerContratoPorCredito(@PathVariable Long idCredito) {
        return contratoCreditoService.obtenerContratoPorCredito(idCredito);
    }
}