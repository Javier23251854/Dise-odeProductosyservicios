package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.model.Analista;
import pe.edu.utp.microcreditos.record.AnalistaRequest;
import pe.edu.utp.microcreditos.record.AnalistaResponse;

public interface AnalistaService {

    Analista obtenerAnalistaPorId(Long id);

    Analista buscarPorCodigoEmpleado(String codigoEmpleado);

    Analista obtenerAnalistaActivoDisponible();

    AnalistaResponse obtenerAnalistaResponsePorId(Long id);

    AnalistaResponse buscarResponsePorCodigoEmpleado(String codigoEmpleado);

    AnalistaResponse actualizarAnalista(Long id, AnalistaRequest request);

    AnalistaResponse cambiarEstadoAnalista(Long id, String estado);
}