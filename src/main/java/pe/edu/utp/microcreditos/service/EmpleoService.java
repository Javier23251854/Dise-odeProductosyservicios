package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.EmpleoRequest;
import pe.edu.utp.microcreditos.record.EmpleoResponse;

import java.util.List;

public interface EmpleoService {
    EmpleoResponse crearEmpleo(Long idCliente, EmpleoRequest request);
    EmpleoResponse obtenerEmpleoPorId(Long id);
    List<EmpleoResponse> listarEmpleosPorCliente(Long idCliente);
    EmpleoResponse actualizarEmpleo(Long id, EmpleoRequest request);
    void eliminarEmpleo(Long id);
}