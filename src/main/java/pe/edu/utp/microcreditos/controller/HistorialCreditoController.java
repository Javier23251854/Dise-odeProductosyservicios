package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.utp.microcreditos.record.HistorialCreditoRequest;
import pe.edu.utp.microcreditos.record.HistorialCreditoResponse;
import pe.edu.utp.microcreditos.service.HistorialCreditoService;

import java.util.List;

@RestController
@RequestMapping("/api/historiales-crediticios")
@RequiredArgsConstructor
public class HistorialCreditoController {

    private final HistorialCreditoService
            historialCreditoService;

    @PostMapping
    public ResponseEntity<HistorialCreditoResponse>
    registrarConsulta(
            @Valid
            @RequestBody
            HistorialCreditoRequest request) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        historialCreditoService
                                .registrarConsulta(request)
                );
    }

    @GetMapping("/cliente/{idCliente}/ultimo")
    public ResponseEntity<HistorialCreditoResponse>
    obtenerUltimoPorCliente(
            @PathVariable Long idCliente) {

        return ResponseEntity.ok(
                historialCreditoService
                        .obtenerUltimoPorCliente(
                                idCliente
                        )
        );
    }

    @GetMapping("/cliente/{idCliente}")
    public ResponseEntity<List<HistorialCreditoResponse>>
    listarPorCliente(
            @PathVariable Long idCliente) {

        return ResponseEntity.ok(
                historialCreditoService
                        .listarPorCliente(idCliente)
        );
    }
}
