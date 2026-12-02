package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.PagoRequest;
import pe.edu.utp.microcreditos.record.PagoResponse;

import java.time.LocalDate;
import java.util.List;

public interface PagoService {

    PagoResponse registrarPago(PagoRequest request);

    List<PagoResponse> listarPagosPorCuota(Long idCuota);

    List<PagoResponse> listarPagosPorRangoFechas(LocalDate fechaInicio, LocalDate fechaFin);
}