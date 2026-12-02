package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.utp.microcreditos.record.ReprogramacionRequest;
import pe.edu.utp.microcreditos.record.ReprogramacionResponse;
import pe.edu.utp.microcreditos.service.ReprogramacionService;

import java.util.List;

@RestController
@RequestMapping("/api/reprogramaciones")
@RequiredArgsConstructor
public class ReprogramacionController {

    private final ReprogramacionService
            reprogramacionService;

    @PostMapping
    public ResponseEntity<ReprogramacionResponse>
    solicitarReprogramacion(
            @Valid
            @RequestBody
            ReprogramacionRequest request) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        reprogramacionService
                                .solicitarReprogramacion(
                                        request
                                )
                );
    }

    @PatchMapping("/{id}/aprobar")
    public ResponseEntity<ReprogramacionResponse>
    aprobarReprogramacion(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reprogramacionService
                        .aprobarReprogramacion(id)
        );
    }

    @PatchMapping("/{id}/rechazar")
    public ResponseEntity<ReprogramacionResponse>
    rechazarReprogramacion(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reprogramacionService
                        .rechazarReprogramacion(id)
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReprogramacionResponse>
    obtenerPorId(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                reprogramacionService
                        .obtenerPorId(id)
        );
    }

    @GetMapping
    public ResponseEntity<List<ReprogramacionResponse>>
    listarReprogramacionesPorEstado(
            @RequestParam String estado) {

        return ResponseEntity.ok(
                reprogramacionService
                        .listarPorEstado(estado)
        );
    }

    @GetMapping("/credito/{idCredito}")
    public ResponseEntity<List<ReprogramacionResponse>>
    listarPorCredito(
            @PathVariable Long idCredito) {

        return ResponseEntity.ok(
                reprogramacionService
                        .listarPorCredito(idCredito)
        );
    }
}
