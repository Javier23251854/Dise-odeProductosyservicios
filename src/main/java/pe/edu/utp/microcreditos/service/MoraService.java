package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.MoraResponse;

public interface MoraService {

    MoraResponse calcularMoraDeCuota(Long idCuota);

    MoraResponse condonarMora(Long idMora);

    void actualizarMoraDeCuotasVencidas();
}
