package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.HistorialCredito;
import pe.edu.utp.microcreditos.record.HistorialCreditoRequest;
import pe.edu.utp.microcreditos.record.HistorialCreditoResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.HistorialCreditoRepository;
import pe.edu.utp.microcreditos.service.HistorialCreditoService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HistorialCreditoServiceImpl
        implements HistorialCreditoService {

    private static final String CLIENTE = "Cliente";

    private final HistorialCreditoRepository
            historialCreditoRepository;
    private final ClienteRepository clienteRepository;

    @Override
    @Transactional
    public HistorialCreditoResponse registrarConsulta(
            HistorialCreditoRequest request) {

        validarRequest(request);

        Cliente cliente = obtenerCliente(
                request.getIdCliente()
        );

        String entidad =
                request.getEntidadConsultada().trim();

        LocalDate hoy =
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                );

        boolean duplicada = historialCreditoRepository
                .existsByClienteAndEntidadConsultadaIgnoreCaseAndFechaConsulta(
                        cliente,
                        entidad,
                        hoy
                );

        if (duplicada) {
            throw new ReglaNegocioException(
                    "Ya existe una consulta del historial "
                            + "para esta entidad en la fecha actual"
            );
        }

        HistorialCredito historial =
                new HistorialCredito();

        try {
            historial.registrarConsulta(
                    cliente,
                    entidad,
                    request.getCalificacion(),
                    BigDecimal.valueOf(
                            request.getDeudaVigente()
                    ),
                    BigDecimal.valueOf(
                            request.getDeudaAtrasada()
                    )
            );
        } catch (IllegalArgumentException exception) {
            throw new ReglaNegocioException(
                    exception.getMessage()
            );
        }

        HistorialCredito guardado =
                historialCreditoRepository.save(
                        historial
                );

        return mapToResponse(guardado);
    }

    @Override
    @Transactional(readOnly = true)
    public HistorialCreditoResponse
    obtenerUltimoPorCliente(Long idCliente) {

        Cliente cliente = obtenerCliente(idCliente);

        HistorialCredito historial =
                historialCreditoRepository
                        .findTopByClienteOrderByFechaConsultaDesc(
                                cliente
                        )
                        .orElseThrow(() ->
                                new RecursoNoEncontradoException(
                                        "HistorialCredito",
                                        "idCliente",
                                        String.valueOf(idCliente)
                                )
                        );

        return mapToResponse(historial);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HistorialCreditoResponse>
    listarPorCliente(Long idCliente) {

        Cliente cliente = obtenerCliente(idCliente);

        return historialCreditoRepository
                .findByClienteOrderByFechaConsultaDesc(
                        cliente
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private Cliente obtenerCliente(Long idCliente) {
        if (idCliente == null) {
            throw new ReglaNegocioException(
                    "El identificador del cliente "
                            + "es obligatorio"
            );
        }

        return clienteRepository.findById(idCliente)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CLIENTE,
                                idCliente
                        )
                );
    }

    private void validarRequest(
            HistorialCreditoRequest request) {

        if (request == null) {
            throw new ReglaNegocioException(
                    "Los datos del historial "
                            + "son obligatorios"
            );
        }

        if (request.getIdCliente() == null) {
            throw new ReglaNegocioException(
                    "El identificador del cliente "
                            + "es obligatorio"
            );
        }

        if (request.getEntidadConsultada() == null
                || request.getEntidadConsultada()
                .isBlank()) {

            throw new ReglaNegocioException(
                    "La entidad consultada es obligatoria"
            );
        }

        if (request.getCalificacion() == null) {
            throw new ReglaNegocioException(
                    "La calificación es obligatoria"
            );
        }

        if (request.getDeudaVigente() == null
                || request.getDeudaVigente() < 0) {

            throw new ReglaNegocioException(
                    "La deuda vigente no puede "
                            + "ser nula ni negativa"
            );
        }

        if (request.getDeudaAtrasada() == null
                || request.getDeudaAtrasada() < 0) {

            throw new ReglaNegocioException(
                    "La deuda atrasada no puede "
                            + "ser nula ni negativa"
            );
        }
    }

    private HistorialCreditoResponse mapToResponse(
            HistorialCredito historial) {

        HistorialCreditoResponse response =
                new HistorialCreditoResponse();

        response.setIdHistorial(
                historial.getIdHistorial()
        );
        response.setEntidadConsultada(
                historial.getEntidadConsultada()
        );
        response.setCalificacion(
                historial.getCalificacion().name()
        );
        response.setDeudaVigente(
                DecimalUtils.toDouble(
                        historial.getDeudaVigente()
                )
        );
        response.setDeudaAtrasada(
                DecimalUtils.toDouble(
                        historial.getDeudaAtrasada()
                )
        );
        response.setDeudaTotal(
                DecimalUtils.toDouble(
                        historial.calcularDeudaTotal()
                )
        );
        response.setFechaConsulta(
                historial.getFechaConsulta()
        );
        response.setTieneAtraso(
                historial.tieneAtraso()
        );
        response.setRiesgoAlto(
                historial.esRiesgoAlto()
        );
        response.setConsultaReciente(
                historial.consultaReciente(6)
        );
        response.setAptoParaEvaluacion(
                historial.esAptoParaEvaluacion()
        );

        if (historial.getCliente() != null) {
            response.setIdCliente(
                    historial.getCliente()
                            .getIdCliente()
            );
            response.setCodigoCliente(
                    historial.getCliente()
                            .getCodigoCliente()
            );
            response.setNombreCliente(
                    historial.getCliente()
                            .getNombreCompleto()
            );
        }

        return response;
    }
}
