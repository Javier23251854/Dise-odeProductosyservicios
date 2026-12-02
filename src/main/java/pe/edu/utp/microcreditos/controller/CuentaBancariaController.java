package pe.edu.utp.microcreditos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.record.CuentaBancariaRequest;
import pe.edu.utp.microcreditos.record.CuentaBancariaResponse;
import pe.edu.utp.microcreditos.service.CuentaBancariaService;

import java.util.List;

@RestController
@RequestMapping("/api/cuentas-bancarias")
@RequiredArgsConstructor
public class CuentaBancariaController {

    private final CuentaBancariaService cuentaBancariaService;

    @PostMapping
    public CuentaBancariaResponse registrarCuenta(@Valid @RequestBody CuentaBancariaRequest request) {
        return cuentaBancariaService.registrarCuenta(request);
    }

    @GetMapping("/{idCuenta}")
    public CuentaBancariaResponse obtenerCuentaPorId(@PathVariable Long idCuenta) {
        return cuentaBancariaService.obtenerCuentaPorId(idCuenta);
    }

    @GetMapping("/cliente/{idCliente}")
    public List<CuentaBancariaResponse> listarCuentasPorCliente(@PathVariable Long idCliente) {
        return cuentaBancariaService.listarCuentasPorCliente(idCliente);
    }

    @PutMapping("/{idCuenta}")
    public CuentaBancariaResponse actualizarCuenta(@PathVariable Long idCuenta,
                                                   @Valid @RequestBody CuentaBancariaRequest request) {
        return cuentaBancariaService.actualizarCuenta(idCuenta, request);
    }
}