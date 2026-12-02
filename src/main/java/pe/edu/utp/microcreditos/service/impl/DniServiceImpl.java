package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.record.DniRequest;
import pe.edu.utp.microcreditos.record.DniResponse;
import pe.edu.utp.microcreditos.service.ClienteService;
import pe.edu.utp.microcreditos.service.DniService;

@Service
@RequiredArgsConstructor
public class DniServiceImpl implements DniService {

    private final ClienteService clienteService;

    @Override
    public DniResponse asignarDniACliente(Long idCliente, DniRequest request) {
        return clienteService.asignarDni(idCliente, request);
    }

    @Override
    public DniResponse obtenerDniPorCliente(Long idCliente) {
        return clienteService.obtenerDniPorCliente(idCliente);
    }
}