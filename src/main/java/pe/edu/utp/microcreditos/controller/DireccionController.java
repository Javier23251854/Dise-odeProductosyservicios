package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.DireccionRequest;
import pe.edu.utp.microcreditos.record.DireccionResponse;
import pe.edu.utp.microcreditos.service.DireccionService;

import java.util.List;

@RestController
@RequestMapping("/api/clientes/{idCliente}/direcciones")
@RequiredArgsConstructor
public class DireccionController {

    private final DireccionService direccionService;

    @PostMapping
    public ResponseEntity<DireccionResponse> agregarDireccion(@PathVariable Long idCliente,
                                                              @Valid @RequestBody DireccionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(direccionService.agregarDireccion(idCliente, request));
    }

    @GetMapping
    public ResponseEntity<List<DireccionResponse>> listarDirecciones(@PathVariable Long idCliente) {
        return ResponseEntity.ok(direccionService.listarDireccionesPorCliente(idCliente));
    }

    @GetMapping("/{idDireccion}")
    public ResponseEntity<DireccionResponse> obtenerDireccion(@PathVariable Long idDireccion) {
        return ResponseEntity.ok(direccionService.obtenerDireccionPorId(idDireccion));
    }

    @PutMapping("/{idDireccion}")
    public ResponseEntity<DireccionResponse> actualizarDireccion(@PathVariable Long idDireccion,
                                                                 @Valid @RequestBody DireccionRequest request) {
        return ResponseEntity.ok(direccionService.actualizarDireccion(idDireccion, request));
    }

    @DeleteMapping("/{idDireccion}")
    public ResponseEntity<Void> eliminarDireccion(@PathVariable Long idDireccion) {
        direccionService.eliminarDireccion(idDireccion);
        return ResponseEntity.noContent().build();
    }
}
