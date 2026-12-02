package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.DniRequest;
import pe.edu.utp.microcreditos.record.DniResponse;

public interface DniService {

    DniResponse asignarDniACliente(Long idCliente, DniRequest request);

    DniResponse obtenerDniPorCliente(Long idCliente);
}