package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.ReferenciaPersonalRequest;
import pe.edu.utp.microcreditos.record.ReferenciaPersonalResponse;

import java.util.List;

public interface ReferenciaPersonalService {
    ReferenciaPersonalResponse crearReferencia(ReferenciaPersonalRequest request);
    ReferenciaPersonalResponse obtenerReferenciaPorId(Long id);
    List<ReferenciaPersonalResponse> listarReferenciasPorCliente(Long idCliente);
    ReferenciaPersonalResponse actualizarReferencia(Long id, ReferenciaPersonalRequest request);
    void eliminarReferencia(Long id);
}