package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.PagoRequest;
import pe.edu.utp.microcreditos.record.PagoResponse;
import pe.edu.utp.microcreditos.service.PagoService;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/pagos")
@RequiredArgsConstructor
public class PagoController {

    private final PagoService pagoService;

    @PostMapping
    public ResponseEntity<PagoResponse> registrarPago(@Valid @RequestBody PagoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pagoService.registrarPago(request));
    }

    @GetMapping("/cuota/{idCuota}")
    public ResponseEntity<List<PagoResponse>> listarPagosPorCuota(@PathVariable Long idCuota) {
        return ResponseEntity.ok(pagoService.listarPagosPorCuota(idCuota));
    }

    @GetMapping("/fechas")
    public ResponseEntity<List<PagoResponse>> listarPagosPorFechas(@RequestParam LocalDate fechaInicio,
                                                                   @RequestParam LocalDate fechaFin) {
        return ResponseEntity.ok(pagoService.listarPagosPorRangoFechas(fechaInicio, fechaFin));
    }
}