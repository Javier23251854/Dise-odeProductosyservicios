package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.utp.microcreditos.record.ProcesoAprobacionResponse;
import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;
import pe.edu.utp.microcreditos.patron.facade.ProcesoAprobacionFacade;

@RestController
@RequestMapping("/api/procesos")
@RequiredArgsConstructor
public class ProcesoAprobacionController {

    private final ProcesoAprobacionFacade procesoAprobacionFacade;

    @PostMapping("/credito-completo")
    public ResponseEntity<ProcesoAprobacionResponse> procesarCreditoCompleto(
            @Valid @RequestBody SolicitudCreditoRequest request) {

        ProcesoAprobacionResponse response =
                procesoAprobacionFacade.procesarCreditoCompleto(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}
