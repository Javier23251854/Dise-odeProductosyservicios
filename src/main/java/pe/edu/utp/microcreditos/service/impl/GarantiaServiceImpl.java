package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.Garantia;
import pe.edu.utp.microcreditos.model.enums.EstadoGarantia;
import pe.edu.utp.microcreditos.record.GarantiaRequest;
import pe.edu.utp.microcreditos.record.GarantiaResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.GarantiaRepository;
import pe.edu.utp.microcreditos.service.GarantiaService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class GarantiaServiceImpl implements GarantiaService {

    private static final String CREDITO = "Credito";
    private static final String GARANTIA = "Garantia";

    private final GarantiaRepository garantiaRepository;
    private final CreditoRepository creditoRepository;

    @Override
    @Transactional
    public GarantiaResponse registrarGarantia(GarantiaRequest request) {
        Credito credito = creditoRepository.findById(request.getIdCredito())
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, request.getIdCredito()));

        if (credito.estaCancelado()) {
            throw new ReglaNegocioException("No se puede registrar garantía sobre un crédito cancelado");
        }

        Garantia garantia = new Garantia();
        garantia.setTipoGarantia(request.getTipoGarantia());
        garantia.setDescripcion(request.getDescripcion());
        garantia.setValorComercial(request.getValorComercial());
        garantia.setEstadoGarantia(EstadoGarantia.ACTIVA);
        garantia.setCredito(credito);

        return mapToResponse(garantiaRepository.save(garantia));
    }

    @Override
    public GarantiaResponse obtenerGarantiaPorId(Long id) {
        return mapToResponse(garantiaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(GARANTIA, id)));
    }

    @Override
    public List<GarantiaResponse> listarGarantiasPorCredito(Long idCredito) {
        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() -> new RecursoNoEncontradoException(CREDITO, idCredito));

        return garantiaRepository.findByCredito(credito)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional
    public GarantiaResponse actualizarValorGarantia(Long id, Double nuevoValor) {
        Garantia garantia = garantiaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(GARANTIA, id));

        // === USO DEL MÉTODO ===
        garantia.actualizarValor(nuevoValor);

        return mapToResponse(garantiaRepository.save(garantia));
    }

    @Override
    @Transactional
    public GarantiaResponse liberarGarantia(Long id) {
        Garantia garantia = garantiaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException(GARANTIA, id));

        // Validamos que esté activa usando el método de la entidad
        if (!garantia.estaActiva()) {
            throw new ReglaNegocioException("La garantía no está activa, no se puede liberar");
        }

        garantia.setEstadoGarantia(EstadoGarantia.LIBERADA);
        return mapToResponse(garantiaRepository.save(garantia));
    }

    private GarantiaResponse mapToResponse(Garantia garantia) {
        GarantiaResponse response = new GarantiaResponse();
        response.setIdGarantia(garantia.getIdGarantia());
        response.setTipoGarantia(garantia.getTipoGarantia());
        response.setDescripcion(garantia.getDescripcion());
        response.setValorComercial(DecimalUtils.toDouble(garantia.getValorComercial()));
        response.setEstadoGarantia(garantia.getEstadoGarantia());
        response.setIdCredito(garantia.getCredito().getIdCredito());
        response.setNumeroCredito(garantia.getCredito().getNumeroCredito());
        return response;
    }
}