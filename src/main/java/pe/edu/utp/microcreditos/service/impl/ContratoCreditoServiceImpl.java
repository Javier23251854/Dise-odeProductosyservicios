package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.ContratoCredito;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.record.ContratoCreditoRequest;
import pe.edu.utp.microcreditos.record.ContratoCreditoResponse;
import pe.edu.utp.microcreditos.repository.ContratoCreditoRepository;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.service.ContratoCreditoService;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ContratoCreditoServiceImpl
        implements ContratoCreditoService {

    private static final String CREDITO = "Credito";

    private final ContratoCreditoRepository
            contratoCreditoRepository;
    private final CreditoRepository creditoRepository;

    @Override
    @Transactional
    public ContratoCreditoResponse generarContrato(
            Long idCredito,
            ContratoCreditoRequest request) {

        if (request == null) {
            throw new ReglaNegocioException(
                    "Los datos del contrato son obligatorios"
            );
        }

        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        if (!EstadoCredito.APROBADO.equals(
                credito.getEstadoCredito()
        )) {
            throw new ReglaNegocioException(
                    "Solo se puede generar contrato "
                            + "para créditos en estado APROBADO"
            );
        }

        if (contratoCreditoRepository
                .findByCredito(credito)
                .isPresent()) {

            throw new ReglaNegocioException(
                    "El crédito ya tiene un contrato generado"
            );
        }

        ContratoCredito contrato =
                new ContratoCredito();

        contrato.setCredito(credito);

        contrato.generarContrato(
                generarNumeroContrato(),
                request.getFechaInicio(),
                request.getFechaFin(),
                request.getCondiciones()
        );

        ContratoCredito guardado =
                contratoCreditoRepository.save(contrato);

        return mapToResponse(guardado);
    }

    @Override
    @Transactional(readOnly = true)
    public ContratoCreditoResponse
    obtenerContratoPorCredito(Long idCredito) {

        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        ContratoCredito contrato =
                contratoCreditoRepository
                        .findByCredito(credito)
                        .orElseThrow(() ->
                                new RecursoNoEncontradoException(
                                        "ContratoCredito",
                                        "idCredito",
                                        String.valueOf(idCredito)
                                )
                        );

        return mapToResponse(contrato);
    }

    private ContratoCreditoResponse mapToResponse(
            ContratoCredito contrato) {

        ContratoCreditoResponse response =
                new ContratoCreditoResponse();

        response.setIdContrato(
                contrato.getIdContrato()
        );
        response.setNumeroContrato(
                contrato.getNumeroContrato()
        );
        response.setFechaContrato(
                contrato.getFechaContrato()
        );
        response.setFechaInicio(
                contrato.getFechaInicio()
        );
        response.setFechaFin(
                contrato.getFechaFin()
        );
        response.setCondiciones(
                contrato.getCondiciones()
        );
        response.setVigente(
                contrato.estaVigente()
        );
        response.setIdCredito(
                contrato.getCredito()
                        .getIdCredito()
        );
        response.setNumeroCredito(
                contrato.getCredito()
                        .getNumeroCredito()
        );
        response.setEstadoCredito(
                contrato.getCredito()
                        .getEstadoCredito()
                        .name()
        );

        return response;
    }

    private String generarNumeroContrato() {
        return "CON-"
                + UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .toUpperCase();
    }
}
