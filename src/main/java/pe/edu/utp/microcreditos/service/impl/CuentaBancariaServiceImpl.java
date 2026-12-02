package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.CuentaBancaria;
import pe.edu.utp.microcreditos.record.CuentaBancariaRequest;
import pe.edu.utp.microcreditos.record.CuentaBancariaResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.CuentaBancariaRepository;
import pe.edu.utp.microcreditos.service.CuentaBancariaService;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CuentaBancariaServiceImpl implements CuentaBancariaService {

    private static final String CLIENTE_NO_ENCONTRADO = "Cliente no encontrado";
    private static final String CUENTA_NO_ENCONTRADA = "Cuenta bancaria no encontrada";
    private static final String CLIENTE = "Cliente";
    private static final String CUENTA = "CuentaBancaria";

    private final CuentaBancariaRepository cuentaBancariaRepository;
    private final ClienteRepository clienteRepository;

    @Override
    public CuentaBancariaResponse registrarCuenta(CuentaBancariaRequest request) {
        Cliente cliente = clienteRepository.findById(request.getIdCliente())
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, request.getIdCliente()));

        if (!cliente.esActivo()) {
            throw new ReglaNegocioException("No se puede registrar una cuenta bancaria para un cliente inactivo");
        }

        cuentaBancariaRepository.findByNumeroCuenta(request.getNumeroCuenta())
                .ifPresent(cuenta -> {
                    throw new ReglaNegocioException("El número de cuenta ya está registrado");
                });

        cuentaBancariaRepository.findByCci(request.getCci())
                .ifPresent(cuenta -> {
                    throw new ReglaNegocioException("El CCI ya está registrado");
                });

        CuentaBancaria cuenta = new CuentaBancaria();
        cuenta.setCliente(cliente);
        cuenta.actualizarDatos(
                request.getBanco(),
                request.getNumeroCuenta(),
                request.getCci(),
                request.getTipoCuenta()
        );

        if (!cuenta.validarCuenta()) {
            throw new ReglaNegocioException("La cuenta bancaria no es válida");
        }

        return mapToResponse(cuentaBancariaRepository.save(cuenta));
    }

    @Override
    public CuentaBancariaResponse obtenerCuentaPorId(Long idCuenta) {
        CuentaBancaria cuenta = cuentaBancariaRepository.findById(idCuenta)
                .orElseThrow(() -> new RecursoNoEncontradoException(CUENTA, idCuenta));
        return mapToResponse(cuenta);
    }

    @Override
    public List<CuentaBancariaResponse> listarCuentasPorCliente(Long idCliente) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));
        return cuentaBancariaRepository.findByCliente(cliente)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public CuentaBancariaResponse actualizarCuenta(Long idCuenta, CuentaBancariaRequest request) {
        CuentaBancaria cuenta = cuentaBancariaRepository.findById(idCuenta)
                .orElseThrow(() -> new RecursoNoEncontradoException(CUENTA, idCuenta));

        cuentaBancariaRepository.findByNumeroCuenta(request.getNumeroCuenta())
                .filter(cuentaExistente -> !cuentaExistente.getIdCuenta().equals(idCuenta))
                .ifPresent(cuentaExistente -> {
                    throw new ReglaNegocioException("El número de cuenta ya está registrado en otra cuenta");
                });

        cuentaBancariaRepository.findByCci(request.getCci())
                .filter(cuentaExistente -> !cuentaExistente.getIdCuenta().equals(idCuenta))
                .ifPresent(cuentaExistente -> {
                    throw new ReglaNegocioException("El CCI ya está registrado en otra cuenta");
                });

        cuenta.actualizarDatos(
                request.getBanco(),
                request.getNumeroCuenta(),
                request.getCci(),
                request.getTipoCuenta()
        );

        if (!cuenta.validarCuenta()) {
            throw new ReglaNegocioException("La cuenta bancaria actualizada no es válida");
        }

        return mapToResponse(cuentaBancariaRepository.save(cuenta));
    }

    private CuentaBancariaResponse mapToResponse(CuentaBancaria cuenta) {
        CuentaBancariaResponse response = new CuentaBancariaResponse();
        response.setIdCuenta(cuenta.getIdCuenta());
        response.setBanco(cuenta.getBanco());
        response.setNumeroCuenta(cuenta.getNumeroCuenta());
        response.setCci(cuenta.getCci());
        response.setTipoCuenta(cuenta.getTipoCuenta());
        response.setIdCliente(cuenta.getCliente().getIdCliente());
        response.setNombreCliente(cuenta.getCliente().getNombreCompleto());
        return response;
    }
}