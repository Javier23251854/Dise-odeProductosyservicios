package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Empleo;
import pe.edu.utp.microcreditos.record.EmpleoRequest;
import pe.edu.utp.microcreditos.record.EmpleoResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.EmpleoRepository;
import pe.edu.utp.microcreditos.service.EmpleoService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class EmpleoServiceImpl implements EmpleoService {

    private static final String CLIENTE = "Cliente";
    private static final String EMPLEO = "Empleo";

    private final EmpleoRepository empleoRepository;
    private final ClienteRepository clienteRepository;

    @Override
    @Transactional
    public EmpleoResponse crearEmpleo(Long idCliente, EmpleoRequest request) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));

        Empleo empleo = new Empleo();
        empleo.actualizarEmpleo(
                request.getEmpresa(),
                request.getCargo(),
                request.getTipoContrato(),
                request.getAntiguedadMeses(),
                request.getSueldoMensual()
        );

        // ============================================================
        // USO DEL MÉTODO agregarEmpleo()
        // ============================================================
        cliente.agregarEmpleo(empleo);

        return mapToResponse(empleoRepository.save(empleo));
    }

    @Override
    public EmpleoResponse obtenerEmpleoPorId(Long id) {
        return mapToResponse(empleoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(EMPLEO, id)));
    }

    @Override
    public List<EmpleoResponse> listarEmpleosPorCliente(Long idCliente) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));

        return empleoRepository.findByCliente(cliente)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional
    public EmpleoResponse actualizarEmpleo(Long id, EmpleoRequest request) {
        Empleo empleo = empleoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(EMPLEO, id));

        empleo.actualizarEmpleo(
                request.getEmpresa(),
                request.getCargo(),
                request.getTipoContrato(),
                request.getAntiguedadMeses(),
                request.getSueldoMensual()
        );

        return mapToResponse(empleoRepository.save(empleo));
    }

    @Override
    @Transactional
    public void eliminarEmpleo(Long id) {
        Empleo empleo = empleoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(EMPLEO, id));
        empleoRepository.delete(empleo);
    }

    private EmpleoResponse mapToResponse(Empleo empleo) {
        EmpleoResponse response = new EmpleoResponse();
        response.setIdEmpleo(empleo.getIdEmpleo());
        response.setEmpresa(empleo.getEmpresa());
        response.setCargo(empleo.getCargo());
        response.setTipoContrato(empleo.getTipoContrato());
        response.setAntiguedadMeses(empleo.getAntiguedadMeses());
        response.setSueldoMensual(DecimalUtils.toDouble(empleo.getSueldoMensual()));
        return response;
    }
}