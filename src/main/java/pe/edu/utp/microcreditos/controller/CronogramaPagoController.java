package pe.edu.utp.microcreditos.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.CronogramaResponse;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.service.CronogramaPagoService;

import java.util.List;

@RestController
@RequestMapping("/api/cronogramas")
@RequiredArgsConstructor
public class CronogramaPagoController {

    private final CronogramaPagoService cronogramaPagoService;

    @PostMapping("/credito/{idCredito}")
    public ResponseEntity<CronogramaResponse> generarCronograma(@PathVariable Long idCredito) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cronogramaPagoService.generarCronograma(idCredito));
    }

    @GetMapping("/credito/{idCredito}")
    public ResponseEntity<CronogramaResponse> obtenerCronogramaPorCredito(@PathVariable Long idCredito) {
        return ResponseEntity.ok(cronogramaPagoService.obtenerCronogramaPorCredito(idCredito));
    }

    @GetMapping("/credito/{idCredito}/cuotas")
    public ResponseEntity<List<CuotaResponse>> listarCuotasPorCredito(@PathVariable Long idCredito) {
        return ResponseEntity.ok(cronogramaPagoService.listarCuotasPorCredito(idCredito));
    }
}