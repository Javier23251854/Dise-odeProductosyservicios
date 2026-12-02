package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.CronogramaResponse;
import pe.edu.utp.microcreditos.record.CuotaResponse;

import java.util.List;

public interface CronogramaPagoService {

    CronogramaResponse generarCronograma(Long idCredito);

    CronogramaResponse obtenerCronogramaPorCredito(Long idCredito);

    List<CuotaResponse> listarCuotasPorCredito(Long idCredito);

    List<CronogramaResponse> listarHistorialPorCredito(
            Long idCredito
    );
}