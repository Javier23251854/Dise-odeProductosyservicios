package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.ReferenciaPersonalRequest;
import pe.edu.utp.microcreditos.record.ReferenciaPersonalResponse;
import pe.edu.utp.microcreditos.service.ReferenciaPersonalService;

import java.util.List;

@RestController
@RequestMapping("/api/referencias")
@RequiredArgsConstructor
public class ReferenciaPersonalController {

    private final ReferenciaPersonalService referenciaService;

    @PostMapping
    public ResponseEntity<ReferenciaPersonalResponse> crearReferencia(@Valid @RequestBody ReferenciaPersonalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(referenciaService.crearReferencia(request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReferenciaPersonalResponse> obtenerReferencia(@PathVariable Long id) {
        return ResponseEntity.ok(referenciaService.obtenerReferenciaPorId(id));
    }

    @GetMapping("/cliente/{idCliente}")
    public ResponseEntity<List<ReferenciaPersonalResponse>> listarPorCliente(@PathVariable Long idCliente) {
        return ResponseEntity.ok(referenciaService.listarReferenciasPorCliente(idCliente));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ReferenciaPersonalResponse> actualizarReferencia(@PathVariable Long id,
                                                                           @Valid @RequestBody ReferenciaPersonalRequest request) {
        return ResponseEntity.ok(referenciaService.actualizarReferencia(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarReferencia(@PathVariable Long id) {
        referenciaService.eliminarReferencia(id);
        return ResponseEntity.noContent().build();
    }
}