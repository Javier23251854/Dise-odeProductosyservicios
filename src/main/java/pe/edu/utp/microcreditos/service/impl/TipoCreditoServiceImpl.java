package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.record.TipoCreditoRequest;
import pe.edu.utp.microcreditos.record.TipoCreditoResponse;
import pe.edu.utp.microcreditos.repository.TipoCreditoRepository;
import pe.edu.utp.microcreditos.service.TipoCreditoService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TipoCreditoServiceImpl implements TipoCreditoService {

    private static final String TIPO_CREDITO = "TipoCredito";

    private final TipoCreditoRepository tipoCreditoRepository;

    @Override
    public List<TipoCreditoResponse> listarTiposCredito() {
        return tipoCreditoRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public TipoCreditoResponse obtenerTipoCreditoPorId(Long id) {
        TipoCredito tipoCredito = tipoCreditoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(TIPO_CREDITO, id));
        return mapToResponse(tipoCredito);
    }

    // ================================================================
    // MÉTODO QUE AHORA SÍ SE USA (integrado en SolicitudCreditoServiceImpl)
    // ================================================================
    @Override
    public boolean validarCondiciones(Long idTipoCredito, Double monto, Integer plazoMeses) {
        TipoCredito tipoCredito = tipoCreditoRepository.findById(idTipoCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(TIPO_CREDITO, idTipoCredito));
        return tipoCredito.permiteMonto(monto) && tipoCredito.permitePlazo(plazoMeses);
    }

    @Override
    @Transactional
    public TipoCreditoResponse crearTipoCredito(TipoCreditoRequest request) {
        // Validar duplicado por nombre
        tipoCreditoRepository.findByNombre(request.getNombre())
                .ifPresent(t -> {
                    throw new ReglaNegocioException("Ya existe un tipo de crédito con el nombre: " + request.getNombre());
                });

        TipoCredito tipo = new TipoCredito();
        tipo.setNombre(request.getNombre());
        tipo.setDescripcion(request.getDescripcion());
        tipo.setMontoMinimo(request.getMontoMinimo());
        tipo.setMontoMaximo(request.getMontoMaximo());
        tipo.setTasaInteresBase(request.getTasaInteresBase());
        tipo.setPlazoMinimoMeses(request.getPlazoMinimoMeses());
        tipo.setPlazoMaximoMeses(request.getPlazoMaximoMeses());

        // Usar el método de validación de la entidad
        tipo.validarConfiguracion();

        return mapToResponse(tipoCreditoRepository.save(tipo));
    }

    @Override
    @Transactional
    public TipoCreditoResponse actualizarTipoCredito(Long id, TipoCreditoRequest request) {
        TipoCredito tipo = tipoCreditoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(TIPO_CREDITO, id));

        // Validar duplicado por nombre (excepto el mismo)
        tipoCreditoRepository.findByNombre(request.getNombre())
                .filter(t -> !t.getIdTipoCredito().equals(id))
                .ifPresent(t -> {
                    throw new ReglaNegocioException("Ya existe otro tipo de crédito con el nombre: " + request.getNombre());
                });

        tipo.setNombre(request.getNombre());
        tipo.setDescripcion(request.getDescripcion());
        tipo.setMontoMinimo(request.getMontoMinimo());
        tipo.setMontoMaximo(request.getMontoMaximo());
        tipo.setTasaInteresBase(request.getTasaInteresBase());
        tipo.setPlazoMinimoMeses(request.getPlazoMinimoMeses());
        tipo.setPlazoMaximoMeses(request.getPlazoMaximoMeses());

        // Validar configuración
        tipo.validarConfiguracion();

        return mapToResponse(tipoCreditoRepository.save(tipo));
    }

    private TipoCreditoResponse mapToResponse(TipoCredito tipoCredito) {
        TipoCreditoResponse response = new TipoCreditoResponse();
        response.setIdTipoCredito(tipoCredito.getIdTipoCredito());
        response.setNombre(tipoCredito.getNombre());
        response.setDescripcion(tipoCredito.getDescripcion());
        response.setMontoMinimo(DecimalUtils.toDouble(tipoCredito.getMontoMinimo()));
        response.setMontoMaximo(DecimalUtils.toDouble(tipoCredito.getMontoMaximo()));
        response.setTasaInteresBase(tipoCredito.getTasaInteresBase());
        response.setPlazoMinimoMeses(tipoCredito.getPlazoMinimoMeses());
        response.setPlazoMaximoMeses(tipoCredito.getPlazoMaximoMeses());
        return response;
    }
}