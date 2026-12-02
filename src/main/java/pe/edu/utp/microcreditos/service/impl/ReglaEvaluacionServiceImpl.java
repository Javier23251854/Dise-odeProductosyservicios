package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.ReglaEvaluacion;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionRequest;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionResponse;
import pe.edu.utp.microcreditos.repository.ReglaEvaluacionRepository;
import pe.edu.utp.microcreditos.repository.TipoCreditoRepository;
import pe.edu.utp.microcreditos.service.ReglaEvaluacionService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ReglaEvaluacionServiceImpl implements ReglaEvaluacionService {

    private static final String TIPO_CREDITO = "TipoCredito";
    private static final String REGLA_EVALUACION = "ReglaEvaluacion";

    private final ReglaEvaluacionRepository reglaEvaluacionRepository;
    private final TipoCreditoRepository tipoCreditoRepository;

    @Override
    @Transactional
    public ReglaEvaluacionResponse crearRegla(ReglaEvaluacionRequest request) {
        TipoCredito tipoCredito = tipoCreditoRepository.findById(request.getIdTipoCredito())
                .orElseThrow(() -> new RecursoNoEncontradoException(TIPO_CREDITO, request.getIdTipoCredito()));

        if (EstadoRegla.ACTIVA.equals(request.getEstadoRegla())) {
            reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(tipoCredito, EstadoRegla.ACTIVA)
                    .ifPresent(r -> {
                        throw new ReglaNegocioException(
                                "Ya existe una regla activa para el tipo de crédito " + tipoCredito.getNombre());
                    });
        }

        ReglaEvaluacion regla = new ReglaEvaluacion();
        regla.setNombreRegla(request.getNombreRegla());
        regla.setDescripcion(request.getDescripcion());
        regla.setIngresoMinimo(request.getIngresoMinimo());
        regla.setPuntajeMinimo(request.getPuntajeMinimo());
        regla.setDeudaMaximaPermitida(request.getDeudaMaximaPermitida());
        regla.setEdadMinima(request.getEdadMinima());
        regla.setEdadMaxima(request.getEdadMaxima());
        regla.setEstadoRegla(request.getEstadoRegla());
        regla.setTipoCredito(tipoCredito);

        return mapToResponse(reglaEvaluacionRepository.save(regla));
    }

    @Override
    public ReglaEvaluacionResponse obtenerReglaPorId(Long id) {
        return mapToResponse(reglaEvaluacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(REGLA_EVALUACION, id)));
    }

    @Override
    public List<ReglaEvaluacionResponse> listarReglas() {
        return reglaEvaluacionRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<ReglaEvaluacionResponse> listarReglasPorTipoCredito(Long idTipoCredito) {
        TipoCredito tipoCredito = tipoCreditoRepository.findById(idTipoCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(TIPO_CREDITO, idTipoCredito));

        return reglaEvaluacionRepository.findByTipoCredito(tipoCredito)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional
    public ReglaEvaluacionResponse actualizarRegla(Long id, ReglaEvaluacionRequest request) {
        ReglaEvaluacion regla = reglaEvaluacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(REGLA_EVALUACION, id));

        TipoCredito tipoCredito = tipoCreditoRepository.findById(request.getIdTipoCredito())
                .orElseThrow(() -> new RecursoNoEncontradoException(TIPO_CREDITO, request.getIdTipoCredito()));

        if (EstadoRegla.ACTIVA.equals(request.getEstadoRegla())) {
            reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(tipoCredito, EstadoRegla.ACTIVA)
                    .ifPresent(r -> {
                        if (!r.getIdReglaEvaluacion().equals(id)) {
                            throw new ReglaNegocioException(
                                    "Ya existe otra regla activa para el tipo de crédito " + tipoCredito.getNombre());
                        }
                    });
        }

        regla.setNombreRegla(request.getNombreRegla());
        regla.setDescripcion(request.getDescripcion());
        regla.setIngresoMinimo(request.getIngresoMinimo());
        regla.setPuntajeMinimo(request.getPuntajeMinimo());
        regla.setDeudaMaximaPermitida(request.getDeudaMaximaPermitida());
        regla.setEdadMinima(request.getEdadMinima());
        regla.setEdadMaxima(request.getEdadMaxima());
        regla.setEstadoRegla(request.getEstadoRegla());
        regla.setTipoCredito(tipoCredito);

        return mapToResponse(reglaEvaluacionRepository.save(regla));
    }

    @Override
    @Transactional
    public void eliminarRegla(Long id) {
        ReglaEvaluacion regla = reglaEvaluacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(REGLA_EVALUACION, id));

        regla.setEstadoRegla(EstadoRegla.INACTIVA);
        reglaEvaluacionRepository.save(regla);
    }

    private ReglaEvaluacionResponse mapToResponse(ReglaEvaluacion regla) {
        ReglaEvaluacionResponse response = new ReglaEvaluacionResponse();
        response.setIdReglaEvaluacion(regla.getIdReglaEvaluacion());
        response.setNombreRegla(regla.getNombreRegla());
        response.setDescripcion(regla.getDescripcion());
        response.setIngresoMinimo(DecimalUtils.toDouble(regla.getIngresoMinimo()));
        response.setPuntajeMinimo(regla.getPuntajeMinimo());
        response.setDeudaMaximaPermitida(DecimalUtils.toDouble(regla.getDeudaMaximaPermitida()));
        response.setEdadMinima(regla.getEdadMinima());
        response.setEdadMaxima(regla.getEdadMaxima());
        response.setEstadoRegla(regla.getEstadoRegla());

        if (regla.getTipoCredito() != null) {
            response.setNombreTipoCredito(regla.getTipoCredito().getNombre());
        }

        return response;
    }
}