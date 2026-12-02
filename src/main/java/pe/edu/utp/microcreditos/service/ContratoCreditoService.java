package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.ContratoCreditoRequest;
import pe.edu.utp.microcreditos.record.ContratoCreditoResponse;

public interface ContratoCreditoService {

    ContratoCreditoResponse generarContrato(Long idCredito, ContratoCreditoRequest request);

    ContratoCreditoResponse obtenerContratoPorCredito(Long idCredito);
}