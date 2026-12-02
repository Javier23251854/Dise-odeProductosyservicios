package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.HistorialCreditoRequest;
import pe.edu.utp.microcreditos.record.HistorialCreditoResponse;

import java.util.List;

public interface HistorialCreditoService {

    HistorialCreditoResponse registrarConsulta(
            HistorialCreditoRequest request
    );

    HistorialCreditoResponse obtenerUltimoPorCliente(
            Long idCliente
    );

    List<HistorialCreditoResponse> listarPorCliente(
            Long idCliente
    );
}
