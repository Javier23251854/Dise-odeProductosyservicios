package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionRequest;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionResponse;
import pe.edu.utp.microcreditos.service.ReglaEvaluacionService;

import java.util.List;

@RestController
@RequestMapping("/api/reglas-evaluacion")
@RequiredArgsConstructor
public class ReglaEvaluacionController {

    private final ReglaEvaluacionService reglaEvaluacionService;

    @PostMapping
    public ResponseEntity<ReglaEvaluacionResponse> crearRegla(@Valid @RequestBody ReglaEvaluacionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reglaEvaluacionService.crearRegla(request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReglaEvaluacionResponse> obtenerRegla(@PathVariable Long id) {
        return ResponseEntity.ok(reglaEvaluacionService.obtenerReglaPorId(id));
    }

    @GetMapping
    public ResponseEntity<List<ReglaEvaluacionResponse>> listarReglas() {
        return ResponseEntity.ok(reglaEvaluacionService.listarReglas());
    }

    @GetMapping("/tipo-credito/{idTipoCredito}")
    public ResponseEntity<List<ReglaEvaluacionResponse>> listarReglasPorTipo(@PathVariable Long idTipoCredito) {
        return ResponseEntity.ok(reglaEvaluacionService.listarReglasPorTipoCredito(idTipoCredito));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ReglaEvaluacionResponse> actualizarRegla(@PathVariable Long id,
                                                                   @Valid @RequestBody ReglaEvaluacionRequest request) {
        return ResponseEntity.ok(reglaEvaluacionService.actualizarRegla(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarRegla(@PathVariable Long id) {
        reglaEvaluacionService.eliminarRegla(id);
        return ResponseEntity.noContent().build();
    }
}