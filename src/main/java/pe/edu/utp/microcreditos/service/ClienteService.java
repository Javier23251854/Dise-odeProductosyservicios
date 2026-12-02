package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.record.ClienteRequest;
import pe.edu.utp.microcreditos.record.ClienteResponse;
import pe.edu.utp.microcreditos.record.DniRequest;
import pe.edu.utp.microcreditos.record.DniResponse;

public interface ClienteService {

    ClienteResponse registrarCliente(ClienteRequest request);

    ClienteResponse obtenerClientePorId(Long id);

    ClienteResponse buscarPorCodigo(String codigoCliente);

    Cliente obtenerClienteEntityPorId(Long id);

    ClienteResponse actualizarCliente(Long id, ClienteRequest request);

    ClienteResponse cambiarEstadoCliente(Long id, String estado);

    DniResponse asignarDni(Long idCliente, DniRequest request);

    DniResponse obtenerDniPorCliente(Long idCliente);
}