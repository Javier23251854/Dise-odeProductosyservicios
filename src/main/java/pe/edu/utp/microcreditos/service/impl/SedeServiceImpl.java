package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Sede;
import pe.edu.utp.microcreditos.model.enums.EstadoSede;
import pe.edu.utp.microcreditos.record.SedeRequest;
import pe.edu.utp.microcreditos.record.SedeResponse;
import pe.edu.utp.microcreditos.repository.SedeRepository;
import pe.edu.utp.microcreditos.service.SedeService;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SedeServiceImpl implements SedeService {

    private final SedeRepository sedeRepository;

    @Override
    public List<SedeResponse> listarSedes() {
        return sedeRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public SedeResponse obtenerSedePorId(Long id) {
        Sede sede = sedeRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sede", id));
        return mapToResponse(sede);
    }


    @Override
    @Transactional
    public SedeResponse crearSede(SedeRequest request) {

        sedeRepository.findByNombre(request.getNombre())
                .ifPresent(s -> {
                    throw new ReglaNegocioException("Ya existe una sede con el nombre: " + request.getNombre());
                });

        Sede sede = new Sede();
        sede.setNombre(request.getNombre());
        sede.setDireccion(request.getDireccion());
        sede.setTelefono(request.getTelefono());
        sede.setDistrito(request.getDistrito());
        sede.setEstadoSede(EstadoSede.ACTIVA); // o el que venga en el request

        return mapToResponse(sedeRepository.save(sede));
    }


    @Override
    @Transactional
    public SedeResponse actualizarSede(Long id, SedeRequest request) {
        Sede sede = sedeRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sede", id));


        sedeRepository.findByNombre(request.getNombre())
                .filter(s -> !s.getIdSede().equals(id))
                .ifPresent(s -> {
                    throw new ReglaNegocioException("Ya existe otra sede con el nombre: " + request.getNombre());
                });

        sede.setNombre(request.getNombre());
        sede.setDireccion(request.getDireccion());
        sede.setTelefono(request.getTelefono());
        sede.setDistrito(request.getDistrito());
        if (request.getEstadoSede() != null) {
            sede.cambiarEstado(request.getEstadoSede());
        }

        return mapToResponse(sedeRepository.save(sede));
    }

    private SedeResponse mapToResponse(Sede sede) {
        SedeResponse response = new SedeResponse();
        response.setIdSede(sede.getIdSede());
        response.setNombre(sede.getNombre());
        response.setDireccion(sede.getDireccion());
        response.setTelefono(sede.getTelefono());
        return response;
    }
}