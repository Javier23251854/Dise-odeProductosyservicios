package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.EmpleoRequest;
import pe.edu.utp.microcreditos.record.EmpleoResponse;
import pe.edu.utp.microcreditos.service.EmpleoService;

import java.util.List;

@RestController
@RequestMapping("/api/clientes/{idCliente}/empleos")
@RequiredArgsConstructor
public class EmpleoController {

    private final EmpleoService empleoService;

    @PostMapping
    public ResponseEntity<EmpleoResponse> crearEmpleo(@PathVariable Long idCliente,
                                                      @Valid @RequestBody EmpleoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(empleoService.crearEmpleo(idCliente, request));
    }

    @GetMapping
    public ResponseEntity<List<EmpleoResponse>> listarEmpleos(@PathVariable Long idCliente) {
        return ResponseEntity.ok(empleoService.listarEmpleosPorCliente(idCliente));
    }

    @GetMapping("/{idEmpleo}")
    public ResponseEntity<EmpleoResponse> obtenerEmpleo(@PathVariable Long idEmpleo) {
        return ResponseEntity.ok(empleoService.obtenerEmpleoPorId(idEmpleo));
    }

    @PutMapping("/{idEmpleo}")
    public ResponseEntity<EmpleoResponse> actualizarEmpleo(@PathVariable Long idEmpleo,
                                                           @Valid @RequestBody EmpleoRequest request) {
        return ResponseEntity.ok(empleoService.actualizarEmpleo(idEmpleo, request));
    }

    @DeleteMapping("/{idEmpleo}")
    public ResponseEntity<Void> eliminarEmpleo(@PathVariable Long idEmpleo) {
        empleoService.eliminarEmpleo(idEmpleo);
        return ResponseEntity.noContent().build();
    }
}
