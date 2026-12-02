package pe.edu.utp.microcreditos.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.utp.microcreditos.record.PerfilCrediticioResponse;
import pe.edu.utp.microcreditos.service.PerfilClienteService;

@RestController
@RequestMapping("/api/perfiles-crediticios")
@RequiredArgsConstructor
public class PerfilClienteController {

    private final PerfilClienteService
            perfilClienteService;

    @GetMapping("/clientes/{idCliente}")
    public ResponseEntity<PerfilCrediticioResponse>
    obtenerPerfil(
            @PathVariable Long idCliente) {

        return ResponseEntity.ok(
                perfilClienteService
                        .obtenerPerfil(idCliente)
        );
    }
}
