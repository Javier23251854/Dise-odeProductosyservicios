package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.service.CuotaService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CuotaServiceImpl implements CuotaService {

    private final CuotaRepository cuotaRepository;

    @Override
    public List<CuotaResponse> listarPorEstado(String estado) {
        EstadoCuota estadoEnum;
        try {
            estadoEnum = EstadoCuota.valueOf(estado.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new EstadoInvalidoException("EstadoCuota", estado);
        }
        return cuotaRepository.findByEstadoCuota(estadoEnum)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private CuotaResponse mapToResponse(Cuota cuota) {
        CuotaResponse response = new CuotaResponse();
        response.setIdCuota(cuota.getIdCuota());
        response.setNumeroCuota(cuota.getNumeroCuota());
        response.setFechaVencimiento(cuota.getFechaVencimiento());
        response.setSaldoPendiente(DecimalUtils.toDouble(cuota.getSaldoPendiente()));
        response.setEstadoCuota(cuota.getEstadoCuota().name());
        response.setTotalProgramado(cuota.obtenerTotalProgramadoDecimal().doubleValue());
        return response;
    }
}