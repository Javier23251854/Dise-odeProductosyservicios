package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.AnalistaRequest;
import pe.edu.utp.microcreditos.record.AnalistaResponse;
import pe.edu.utp.microcreditos.service.AnalistaService;

@RestController
@RequestMapping("/api/analistas")
@RequiredArgsConstructor
public class AnalistaController {

    private final AnalistaService analistaService;

    @GetMapping("/{id}")
    public AnalistaResponse obtenerAnalistaPorId(@PathVariable Long id) {
        return analistaService.obtenerAnalistaResponsePorId(id);
    }

    @GetMapping("/codigo/{codigoEmpleado}")
    public AnalistaResponse buscarPorCodigoEmpleado(@PathVariable String codigoEmpleado) {
        return analistaService.buscarResponsePorCodigoEmpleado(codigoEmpleado);
    }

    @PutMapping("/{id}")
    public AnalistaResponse actualizarAnalista(@PathVariable Long id,
                                               @Valid @RequestBody AnalistaRequest request) {
        return analistaService.actualizarAnalista(id, request);
    }

    @PatchMapping("/{id}/estado")
    public AnalistaResponse cambiarEstadoAnalista(@PathVariable Long id,
                                                  @RequestParam String estado) {
        return analistaService.cambiarEstadoAnalista(id, estado);
    }
}