package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.record.PerfilCrediticioResponse;

public interface PerfilClienteService {

    PerfilCrediticioResponse obtenerPerfil(
            Long idCliente
    );

    PerfilCrediticioResponse validarParaEvaluacion(
            Cliente cliente
    );
}

