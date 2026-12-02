package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.SedeRequest;
import pe.edu.utp.microcreditos.record.SedeResponse;

import java.util.List;

public interface SedeService {

    List<SedeResponse> listarSedes();

    SedeResponse obtenerSedePorId(Long id);

    SedeResponse crearSede(SedeRequest request);

    SedeResponse actualizarSede(Long id, SedeRequest request);
}