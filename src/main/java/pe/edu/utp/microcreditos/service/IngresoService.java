package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.IngresoRequest;
import pe.edu.utp.microcreditos.record.IngresoResponse;

import java.util.List;

public interface IngresoService {
    IngresoResponse crearIngreso(Long idCliente, IngresoRequest request);
    IngresoResponse obtenerIngresoPorId(Long id);
    List<IngresoResponse> listarIngresosPorCliente(Long idCliente);
    IngresoResponse actualizarIngreso(Long id, IngresoRequest request);
    void eliminarIngreso(Long id);
}