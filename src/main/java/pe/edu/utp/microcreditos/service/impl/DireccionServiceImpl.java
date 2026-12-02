package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Direccion;
import pe.edu.utp.microcreditos.record.DireccionRequest;
import pe.edu.utp.microcreditos.record.DireccionResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.DireccionRepository;
import pe.edu.utp.microcreditos.service.DireccionService;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DireccionServiceImpl implements DireccionService {

    private static final String CLIENTE = "Cliente";
    private static final String DIRECCION = "Direccion";

    private final DireccionRepository direccionRepository;
    private final ClienteRepository clienteRepository;

    @Override
    @Transactional
    public DireccionResponse agregarDireccion(Long idCliente, DireccionRequest request) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));

        Direccion direccion = new Direccion();
        direccion.actualizarDireccion(
                request.getDepartamento(),
                request.getProvincia(),
                request.getDistrito(),
                request.getDireccionDetalle(),
                request.getReferencia()
        );

        cliente.agregarDireccion(direccion);
        return mapToResponse(direccionRepository.save(direccion));
    }

    @Override
    @Transactional
    public DireccionResponse actualizarDireccion(Long idDireccion, DireccionRequest request) {
        Direccion direccion = direccionRepository.findById(idDireccion)
                .orElseThrow(() -> new RecursoNoEncontradoException(DIRECCION, idDireccion));

        direccion.actualizarDireccion(
                request.getDepartamento(),
                request.getProvincia(),
                request.getDistrito(),
                request.getDireccionDetalle(),
                request.getReferencia()
        );

        return mapToResponse(direccionRepository.save(direccion));
    }

    @Override
    @Transactional
    public void eliminarDireccion(Long idDireccion) {
        Direccion direccion = direccionRepository.findById(idDireccion)
                .orElseThrow(() -> new RecursoNoEncontradoException(DIRECCION, idDireccion));

        direccionRepository.delete(direccion);
    }

    @Override
    public List<DireccionResponse> listarDireccionesPorCliente(Long idCliente) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException(CLIENTE, idCliente));

        return direccionRepository.findByCliente(cliente)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public DireccionResponse obtenerDireccionPorId(Long idDireccion) {
        Direccion direccion = direccionRepository.findById(idDireccion)
                .orElseThrow(() -> new RecursoNoEncontradoException(DIRECCION, idDireccion));

        return mapToResponse(direccion);
    }

    private DireccionResponse mapToResponse(Direccion direccion) {
        DireccionResponse response = new DireccionResponse();
        response.setIdDireccion(direccion.getIdDireccion());
        response.setDepartamento(direccion.getDepartamento());
        response.setProvincia(direccion.getProvincia());
        response.setDistrito(direccion.getDistrito());
        response.setDireccionDetalle(direccion.getDireccionDetalle());
        response.setReferencia(direccion.getReferencia());
        return response;
    }
}