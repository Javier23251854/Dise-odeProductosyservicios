package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.record.DesembolsoRequest;
import pe.edu.utp.microcreditos.service.CreditoService;

import java.util.List;

@RestController
@RequestMapping("/api/creditos")
@RequiredArgsConstructor
public class CreditoController {

    private final CreditoService creditoService;

    @PostMapping("/solicitud/{idSolicitud}")
    public CreditoResponse generarCredito(@PathVariable Long idSolicitud) {
        return creditoService.generarCredito(idSolicitud);
    }

    @GetMapping("/{id}")
    public CreditoResponse obtenerCreditoPorId(@PathVariable Long id) {
        return creditoService.obtenerCreditoPorId(id);
    }

    @GetMapping("/numero/{numeroCredito}")
    public CreditoResponse buscarCreditoPorNumero(@PathVariable String numeroCredito) {
        return creditoService.buscarPorNumeroCredito(numeroCredito);
    }

    @PatchMapping("/{id}/desembolso")
    public CreditoResponse desembolsarCredito(@PathVariable Long id,
                                              @Valid @RequestBody DesembolsoRequest request) {
        return creditoService.desembolsarCredito(id, request);
    }

    @PatchMapping("/{id}/estado")
    public CreditoResponse actualizarEstadoCredito(@PathVariable Long id,
                                                   @RequestParam String estado) {
        return creditoService.actualizarEstadoCredito(id, estado);
    }

    @GetMapping("/estado/{estado}")
    public List<CreditoResponse> listarPorEstado(@PathVariable String estado) {
        return creditoService.listarPorEstado(estado);
    }
}