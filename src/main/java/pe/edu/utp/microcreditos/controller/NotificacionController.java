package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.NotificacionRequest;
import pe.edu.utp.microcreditos.record.NotificacionResponse;
import pe.edu.utp.microcreditos.service.NotificacionService;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notificaciones")
@RequiredArgsConstructor
public class NotificacionController {

    private final NotificacionService notificacionService;

    @PostMapping
    public ResponseEntity<NotificacionResponse> enviarNotificacion(@Valid @RequestBody NotificacionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(notificacionService.enviarNotificacion(request));
    }

    @GetMapping("/cliente/{idCliente}")
    public ResponseEntity<List<NotificacionResponse>> listarPorCliente(@PathVariable Long idCliente) {
        return ResponseEntity.ok(notificacionService.listarPorCliente(idCliente));
    }

    @GetMapping
    public ResponseEntity<List<NotificacionResponse>> listarPorEstado(@RequestParam String estado) {
        return ResponseEntity.ok(notificacionService.listarPorEstado(estado));
    }

    // NUEVO ENDPOINT: Ejecutar scheduler manualmente (para pruebas)
    @PostMapping("/ejecutar-scheduler")
    public ResponseEntity<Map<String, String>> ejecutarSchedulerManual() {
        notificacionService.ejecutarSchedulerManual();
        return ResponseEntity.ok(Map.of("mensaje", "Scheduler ejecutado manualmente correctamente"));
    }
}