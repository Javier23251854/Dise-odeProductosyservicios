package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.GarantiaRequest;
import pe.edu.utp.microcreditos.record.GarantiaResponse;
import pe.edu.utp.microcreditos.service.GarantiaService;

import java.util.List;

@RestController
@RequestMapping("/api/garantias")
@RequiredArgsConstructor
public class GarantiaController {

    private final GarantiaService garantiaService;

    @PostMapping
    public ResponseEntity<GarantiaResponse> registrarGarantia(@Valid @RequestBody GarantiaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(garantiaService.registrarGarantia(request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<GarantiaResponse> obtenerGarantia(@PathVariable Long id) {
        return ResponseEntity.ok(garantiaService.obtenerGarantiaPorId(id));
    }

    @GetMapping("/credito/{idCredito}")
    public ResponseEntity<List<GarantiaResponse>> listarPorCredito(@PathVariable Long idCredito) {
        return ResponseEntity.ok(garantiaService.listarGarantiasPorCredito(idCredito));
    }

    @PatchMapping("/{id}/valor")
    public ResponseEntity<GarantiaResponse> actualizarValor(@PathVariable Long id,
                                                            @RequestParam Double nuevoValor) {
        return ResponseEntity.ok(garantiaService.actualizarValorGarantia(id, nuevoValor));
    }

    @PatchMapping("/{id}/liberar")
    public ResponseEntity<GarantiaResponse> liberarGarantia(@PathVariable Long id) {
        return ResponseEntity.ok(garantiaService.liberarGarantia(id));
    }
}