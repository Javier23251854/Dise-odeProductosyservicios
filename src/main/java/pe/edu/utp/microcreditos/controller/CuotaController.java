package pe.edu.utp.microcreditos.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.service.CuotaService;

import java.util.List;

@RestController
@RequestMapping("/api/cuotas")
@RequiredArgsConstructor
public class CuotaController {

    private final CuotaService cuotaService;

    @GetMapping("/estado/{estado}")
    public ResponseEntity<List<CuotaResponse>> listarPorEstado(@PathVariable String estado) {
        return ResponseEntity.ok(cuotaService.listarPorEstado(estado));
    }
}