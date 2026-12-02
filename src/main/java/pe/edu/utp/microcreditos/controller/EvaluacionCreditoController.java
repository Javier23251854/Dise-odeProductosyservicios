package pe.edu.utp.microcreditos.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.EvaluacionResponse;
import pe.edu.utp.microcreditos.service.EvaluacionCreditoService;

@RestController
@RequestMapping("/api/evaluaciones")
@RequiredArgsConstructor
public class EvaluacionCreditoController {

    private final EvaluacionCreditoService evaluacionCreditoService;

    @PostMapping("/solicitud/{idSolicitud}")
    public ResponseEntity<EvaluacionResponse> evaluarSolicitud(@PathVariable Long idSolicitud) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(evaluacionCreditoService.evaluarSolicitud(idSolicitud));
    }

    @GetMapping("/solicitud/{idSolicitud}")
    public ResponseEntity<EvaluacionResponse> obtenerEvaluacionPorSolicitud(@PathVariable Long idSolicitud) {
        return ResponseEntity.ok(evaluacionCreditoService.obtenerEvaluacionPorSolicitud(idSolicitud));
    }

    @PostMapping("/solicitud/{idSolicitud}/resultado")
    public ResponseEntity<EvaluacionResponse> registrarResultado(@PathVariable Long idSolicitud) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(evaluacionCreditoService.registrarResultadoEvaluacion(idSolicitud));
    }
}