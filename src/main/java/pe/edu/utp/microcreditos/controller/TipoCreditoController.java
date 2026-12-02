package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.TipoCreditoRequest;
import pe.edu.utp.microcreditos.record.TipoCreditoResponse;
import pe.edu.utp.microcreditos.service.TipoCreditoService;

import java.util.List;

@RestController
@RequestMapping("/api/tipos-credito")
@RequiredArgsConstructor
public class TipoCreditoController {

    private final TipoCreditoService tipoCreditoService;

    @GetMapping
    public ResponseEntity<List<TipoCreditoResponse>> listarTiposCredito() {
        return ResponseEntity.ok(tipoCreditoService.listarTiposCredito());
    }

    @GetMapping("/{id}")
    public ResponseEntity<TipoCreditoResponse> obtenerTipoCreditoPorId(@PathVariable Long id) {
        return ResponseEntity.ok(tipoCreditoService.obtenerTipoCreditoPorId(id));
    }

    @PostMapping
    public ResponseEntity<TipoCreditoResponse> crearTipoCredito(@Valid @RequestBody TipoCreditoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tipoCreditoService.crearTipoCredito(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TipoCreditoResponse> actualizarTipoCredito(@PathVariable Long id,
                                                                     @Valid @RequestBody TipoCreditoRequest request) {
        return ResponseEntity.ok(tipoCreditoService.actualizarTipoCredito(id, request));
    }
}