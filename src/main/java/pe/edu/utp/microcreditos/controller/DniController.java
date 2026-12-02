package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Dni;
import pe.edu.utp.microcreditos.record.DniRequest;
import pe.edu.utp.microcreditos.record.DniResponse;
import pe.edu.utp.microcreditos.service.DniService;

@RestController
@RequestMapping("/api/dnis")
@RequiredArgsConstructor
public class DniController {

    private final DniService dniService;

    @PostMapping("/cliente/{idCliente}")
    public DniResponse asignarDniACliente(@PathVariable Long idCliente,
                                          @Valid @RequestBody DniRequest request) {

        Dni dniTemp = new Dni();
        dniTemp.setNumeroDni(request.getNumeroDni());
        if (!dniTemp.numeroValido()) {
            throw new ReglaNegocioException("El número de DNI no es válido (debe tener 8 dígitos).");
        }
        return dniService.asignarDniACliente(idCliente, request);
    }

    @GetMapping("/cliente/{idCliente}")
    public DniResponse obtenerDniPorCliente(@PathVariable Long idCliente) {
        return dniService.obtenerDniPorCliente(idCliente);
    }
}