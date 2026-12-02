package pe.edu.utp.microcreditos.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.utp.microcreditos.record.MoraResponse;
import pe.edu.utp.microcreditos.service.MoraService;

import java.util.Map;

@RestController
@RequestMapping("/api/moras")
@RequiredArgsConstructor
public class MoraController {

    private final MoraService moraService;

    @PostMapping("/cuota/{idCuota}")
    public ResponseEntity<MoraResponse>
    calcularMoraDeCuota(
            @PathVariable Long idCuota) {

        return ResponseEntity.ok(
                moraService.calcularMoraDeCuota(idCuota)
        );
    }

    @PatchMapping("/{idMora}/condonar")
    public ResponseEntity<MoraResponse> condonarMora(
            @PathVariable Long idMora) {

        return ResponseEntity.ok(
                moraService.condonarMora(idMora)
        );
    }

    @PatchMapping("/actualizar-vencidas")
    public ResponseEntity<Map<String, String>>
    actualizarMorasVencidas() {

        moraService.actualizarMoraDeCuotasVencidas();

        return ResponseEntity.ok(
                Map.of(
                        "mensaje",
                        "Moras de cuotas vencidas "
                                + "actualizadas correctamente"
                )
        );
    }
}
