package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Ingreso;
import pe.edu.utp.microcreditos.record.IngresoRequest;
import pe.edu.utp.microcreditos.record.IngresoResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.IngresoRepository;
import pe.edu.utp.microcreditos.service.IngresoService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class IngresoServiceImpl implements IngresoService {

    private static final String CLIENTE = "Cliente";
    private static final String INGRESO = "Ingreso";

    private final IngresoRepository ingresoRepository;
    private final ClienteRepository clienteRepository;

    @Override
    @Transactional
    public IngresoResponse crearIngreso(Long idCliente, IngresoRequest request) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));

        if (!cliente.esActivo()) {
            throw new ReglaNegocioException("No se puede registrar ingreso para un cliente inactivo");
        }

        Ingreso ingreso = new Ingreso();
        ingreso.setMontoMensual(request.getMontoMensual());
        ingreso.setTipoIngreso(request.getTipoIngreso());
        ingreso.setFuenteIngreso(request.getFuenteIngreso());

        // La entidad Cliente mantiene la relación bidireccional y su
        // colección de ingresos como parte del agregado.
        cliente.agregarIngreso(ingreso);
        ingreso.registrar();

        Ingreso ingresoGuardado = ingresoRepository.save(ingreso);

        log.info(
                "Ingreso {} registrado para cliente {}. Ingreso mensual total: {}",
                ingresoGuardado.getIdIngreso(),
                cliente.getIdCliente(),
                cliente.calcularIngresoTotalMensual()
        );

        return mapToResponse(ingresoGuardado);
    }

    @Override
    public IngresoResponse obtenerIngresoPorId(Long id) {
        return mapToResponse(ingresoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(INGRESO, id)));
    }

    @Override
    public List<IngresoResponse> listarIngresosPorCliente(Long idCliente) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));

        return ingresoRepository.findByCliente(cliente)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional
    public IngresoResponse actualizarIngreso(Long id, IngresoRequest request) {
        Ingreso ingreso = ingresoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(INGRESO, id));

        ingreso.actualizarMonto(request.getMontoMensual());
        ingreso.setTipoIngreso(request.getTipoIngreso());
        ingreso.setFuenteIngreso(request.getFuenteIngreso());

        return mapToResponse(ingresoRepository.save(ingreso));
    }

    @Override
    @Transactional
    public void eliminarIngreso(Long id) {
        Ingreso ingreso = ingresoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(INGRESO, id));
        ingresoRepository.delete(ingreso);
    }

    private IngresoResponse mapToResponse(Ingreso ingreso) {
        IngresoResponse response = new IngresoResponse();
        response.setIdIngreso(ingreso.getIdIngreso());
        response.setMontoMensual(DecimalUtils.toDouble(ingreso.getMontoMensual()));
        response.setTipoIngreso(ingreso.getTipoIngreso());
        response.setFuenteIngreso(ingreso.getFuenteIngreso());
        response.setFechaRegistro(ingreso.getFechaRegistro());
        if (ingreso.getCliente() != null) {
            response.setNombreCliente(ingreso.getCliente().getNombreCompleto());
        }
        return response;
    }
}