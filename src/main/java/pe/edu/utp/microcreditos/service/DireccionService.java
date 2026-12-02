package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.DireccionRequest;
import pe.edu.utp.microcreditos.record.DireccionResponse;

import java.util.List;

public interface DireccionService {
    DireccionResponse agregarDireccion(Long idCliente, DireccionRequest request);
    DireccionResponse actualizarDireccion(Long idDireccion, DireccionRequest request);
    void eliminarDireccion(Long idDireccion);
    List<DireccionResponse> listarDireccionesPorCliente(Long idCliente);
    DireccionResponse obtenerDireccionPorId(Long idDireccion);
}