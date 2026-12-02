package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;
import pe.edu.utp.microcreditos.record.SolicitudCreditoResponse;
import pe.edu.utp.microcreditos.service.SolicitudCreditoService;

import java.util.List;

@RestController
@RequestMapping("/api/solicitudes")
@RequiredArgsConstructor
public class SolicitudCreditoController {

    private final SolicitudCreditoService solicitudCreditoService;

    @PostMapping
    public SolicitudCreditoResponse registrarSolicitud(@Valid @RequestBody SolicitudCreditoRequest request) {
        return solicitudCreditoService.registrarSolicitud(request);
    }

    @GetMapping("/{id}")
    public SolicitudCreditoResponse obtenerSolicitudPorId(@PathVariable Long id) {
        return solicitudCreditoService.obtenerSolicitudPorId(id);
    }

    @GetMapping
    public List<SolicitudCreditoResponse> listarSolicitudesPorEstado(@RequestParam String estado) {
        return solicitudCreditoService.listarSolicitudesPorEstado(estado);
    }

    @GetMapping("/cliente/{idCliente}")
    public List<SolicitudCreditoResponse> listarSolicitudesPorCliente(@PathVariable Long idCliente) {
        return solicitudCreditoService.listarSolicitudesPorCliente(idCliente);
    }

    @PatchMapping("/{id}/estado")
    public SolicitudCreditoResponse cambiarEstadoSolicitud(@PathVariable Long id, @RequestParam String estado) {
        return solicitudCreditoService.cambiarEstadoSolicitud(id, estado);
    }
}