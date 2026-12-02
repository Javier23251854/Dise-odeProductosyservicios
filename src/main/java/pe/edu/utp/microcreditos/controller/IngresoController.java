package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.IngresoRequest;
import pe.edu.utp.microcreditos.record.IngresoResponse;
import pe.edu.utp.microcreditos.service.IngresoService;

import java.util.List;

@RestController
@RequestMapping("/api/clientes/{idCliente}/ingresos")
@RequiredArgsConstructor
public class IngresoController {

    private final IngresoService ingresoService;

    @PostMapping
    public ResponseEntity<IngresoResponse> crearIngreso(@PathVariable Long idCliente,
                                                        @Valid @RequestBody IngresoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ingresoService.crearIngreso(idCliente, request));
    }

    @GetMapping
    public ResponseEntity<List<IngresoResponse>> listarIngresos(@PathVariable Long idCliente) {
        return ResponseEntity.ok(ingresoService.listarIngresosPorCliente(idCliente));
    }

    @GetMapping("/{idIngreso}")
    public ResponseEntity<IngresoResponse> obtenerIngreso(@PathVariable Long idIngreso) {
        return ResponseEntity.ok(ingresoService.obtenerIngresoPorId(idIngreso));
    }

    @PutMapping("/{idIngreso}")
    public ResponseEntity<IngresoResponse> actualizarIngreso(@PathVariable Long idIngreso,
                                                             @Valid @RequestBody IngresoRequest request) {
        return ResponseEntity.ok(ingresoService.actualizarIngreso(idIngreso, request));
    }

    @DeleteMapping("/{idIngreso}")
    public ResponseEntity<Void> eliminarIngreso(@PathVariable Long idIngreso) {
        ingresoService.eliminarIngreso(idIngreso);
        return ResponseEntity.noContent().build();
    }
}