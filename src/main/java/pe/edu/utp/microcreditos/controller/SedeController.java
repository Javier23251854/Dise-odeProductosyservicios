package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.SedeRequest;
import pe.edu.utp.microcreditos.record.SedeResponse;
import pe.edu.utp.microcreditos.service.SedeService;

import java.util.List;

@RestController
@RequestMapping("/api/sedes")
@RequiredArgsConstructor
public class SedeController {

    private final SedeService sedeService;

    @GetMapping
    public ResponseEntity<List<SedeResponse>> listarSedes() {
        return ResponseEntity.ok(sedeService.listarSedes());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SedeResponse> obtenerSedePorId(@PathVariable Long id) {
        return ResponseEntity.ok(sedeService.obtenerSedePorId(id));
    }

    // Nuevo endpoint para crear sede
    @PostMapping
    public ResponseEntity<SedeResponse> crearSede(@Valid @RequestBody SedeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sedeService.crearSede(request));
    }

    // Nuevo endpoint para actualizar sede
    @PutMapping("/{id}")
    public ResponseEntity<SedeResponse> actualizarSede(@PathVariable Long id,
                                                       @Valid @RequestBody SedeRequest request) {
        return ResponseEntity.ok(sedeService.actualizarSede(id, request));
    }
}