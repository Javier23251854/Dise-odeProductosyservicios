package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.DesembolsoRequest;
import pe.edu.utp.microcreditos.record.DesembolsoResponse;

public interface DesembolsoService {

    DesembolsoResponse registrarDesembolso(Long idCredito, DesembolsoRequest request);

    DesembolsoResponse obtenerPorCredito(Long idCredito);
}