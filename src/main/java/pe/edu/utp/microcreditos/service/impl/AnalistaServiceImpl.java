package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Analista;
import pe.edu.utp.microcreditos.model.enums.EstadoAnalista;
import pe.edu.utp.microcreditos.record.AnalistaRequest;
import pe.edu.utp.microcreditos.record.AnalistaResponse;
import pe.edu.utp.microcreditos.repository.AnalistaRepository;
import pe.edu.utp.microcreditos.service.AnalistaService;

@Service
@RequiredArgsConstructor
public class AnalistaServiceImpl implements AnalistaService {

    private final AnalistaRepository analistaRepository;

    @Override
    public Analista obtenerAnalistaPorId(Long id) {
        return analistaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Analista", id));
    }

    @Override
    public Analista buscarPorCodigoEmpleado(String codigoEmpleado) {
        return analistaRepository.findByCodigoEmpleado(codigoEmpleado)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException("Analista", "codigoEmpleado", codigoEmpleado));
    }

    @Override
    public Analista obtenerAnalistaActivoDisponible() {
        return analistaRepository.findAll().stream()
                .filter(Analista::estaActivo)
                .findFirst()
                .orElseThrow(() -> new ReglaNegocioException("No hay analistas activos disponibles"));
    }

    @Override
    public AnalistaResponse obtenerAnalistaResponsePorId(Long id) {
        return mapToResponse(obtenerAnalistaPorId(id));
    }

    @Override
    public AnalistaResponse buscarResponsePorCodigoEmpleado(String codigoEmpleado) {
        return mapToResponse(buscarPorCodigoEmpleado(codigoEmpleado));
    }

    @Override
    public AnalistaResponse actualizarAnalista(Long id, AnalistaRequest request) {
        Analista analista = obtenerAnalistaPorId(id);

        analistaRepository.findByCorreo(request.getCorreo())
                .filter(a -> !a.getIdAnalista().equals(id))
                .ifPresent(a -> {
                    throw new ReglaNegocioException(
                            "Ya existe un analista registrado con el correo: " + request.getCorreo());
                });

        analista.actualizarDatos(
                request.getNombres(),
                request.getApellidos(),
                request.getCorreo()
        );

        return mapToResponse(analistaRepository.save(analista));
    }

    @Override
    public AnalistaResponse cambiarEstadoAnalista(Long id, String estado) {
        Analista analista = obtenerAnalistaPorId(id);

        EstadoAnalista nuevoEstado;
        try {
            nuevoEstado = EstadoAnalista.valueOf(estado.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new EstadoInvalidoException("EstadoAnalista", estado);
        }

        analista.cambiarEstado(nuevoEstado);
        return mapToResponse(analistaRepository.save(analista));
    }

    private AnalistaResponse mapToResponse(Analista analista) {
        AnalistaResponse response = new AnalistaResponse();
        response.setIdAnalista(analista.getIdAnalista());
        response.setCodigoEmpleado(analista.getCodigoEmpleado());
        response.setNombresCompletos(analista.getNombreCompleto());
        response.setCorreo(analista.getCorreo());
        response.setEstadoAnalista(analista.getEstadoAnalista().name());
        response.setActivo(analista.estaActivo());
        return response;
    }
}