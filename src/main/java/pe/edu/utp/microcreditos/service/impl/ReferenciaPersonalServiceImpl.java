package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.ReferenciaPersonal;
import pe.edu.utp.microcreditos.record.ReferenciaPersonalRequest;
import pe.edu.utp.microcreditos.record.ReferenciaPersonalResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.ReferenciaPersonalRepository;
import pe.edu.utp.microcreditos.service.ReferenciaPersonalService;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ReferenciaPersonalServiceImpl implements ReferenciaPersonalService {

    private static final String CLIENTE = "Cliente";
    private static final String REFERENCIA_PERSONAL = "ReferenciaPersonal";

    private final ReferenciaPersonalRepository referenciaRepository;
    private final ClienteRepository clienteRepository;

    @Override
    @Transactional
    public ReferenciaPersonalResponse crearReferencia(ReferenciaPersonalRequest request) {
        Cliente cliente = clienteRepository.findById(request.getIdCliente())
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, request.getIdCliente()));

        if (!cliente.esActivo()) {
            throw new ReglaNegocioException("No se puede registrar referencia para un cliente inactivo");
        }

        ReferenciaPersonal referencia = new ReferenciaPersonal();
        referencia.actualizarReferencia(
                request.getNombres(),
                request.getApellidos(),
                request.getParentesco(),
                request.getTelefono()
        );

        cliente.agregarReferencia(referencia);
        return mapToResponse(referenciaRepository.save(referencia));
    }

    @Override
    public ReferenciaPersonalResponse obtenerReferenciaPorId(Long id) {
        return mapToResponse(referenciaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(REFERENCIA_PERSONAL, id)));
    }

    @Override
    public List<ReferenciaPersonalResponse> listarReferenciasPorCliente(Long idCliente) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));

        return referenciaRepository.findByCliente(cliente)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional
    public ReferenciaPersonalResponse actualizarReferencia(Long id, ReferenciaPersonalRequest request) {
        ReferenciaPersonal referencia = referenciaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(REFERENCIA_PERSONAL, id));

        if (request.getIdCliente() != null && !request.getIdCliente().equals(referencia.getCliente().getIdCliente())) {
            Cliente nuevoCliente = clienteRepository.findById(request.getIdCliente())
                    .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, request.getIdCliente()));
            if (!nuevoCliente.esActivo()) {
                throw new ReglaNegocioException("No se puede asignar referencia a un cliente inactivo");
            }
            referencia.setCliente(nuevoCliente);
        }

        referencia.actualizarReferencia(
                request.getNombres(),
                request.getApellidos(),
                request.getParentesco(),
                request.getTelefono()
        );

        return mapToResponse(referenciaRepository.save(referencia));
    }

    @Override
    @Transactional
    public void eliminarReferencia(Long id) {
        ReferenciaPersonal referencia = referenciaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(REFERENCIA_PERSONAL, id));
        referenciaRepository.delete(referencia);
    }

    private ReferenciaPersonalResponse mapToResponse(ReferenciaPersonal referencia) {
        ReferenciaPersonalResponse response = new ReferenciaPersonalResponse();
        response.setIdReferencia(referencia.getIdReferencia());
        response.setNombres(referencia.getNombres());
        response.setApellidos(referencia.getApellidos());
        response.setParentesco(referencia.getParentesco());
        response.setTelefono(referencia.getTelefono());
        if (referencia.getCliente() != null) {
            response.setNombreCliente(referencia.getCliente().getNombreCompleto());
        }
        return response;
    }
}