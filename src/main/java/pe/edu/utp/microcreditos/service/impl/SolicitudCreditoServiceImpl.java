package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Sede;
import pe.edu.utp.microcreditos.model.SolicitudCredito;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoSolicitud;
import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;
import pe.edu.utp.microcreditos.record.SolicitudCreditoResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.SedeRepository;
import pe.edu.utp.microcreditos.repository.SolicitudCreditoRepository;
import pe.edu.utp.microcreditos.repository.TipoCreditoRepository;
import pe.edu.utp.microcreditos.service.SolicitudCreditoService;
import pe.edu.utp.microcreditos.service.TipoCreditoService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SolicitudCreditoServiceImpl implements SolicitudCreditoService {

    private final SolicitudCreditoRepository solicitudCreditoRepository;
    private final ClienteRepository clienteRepository;
    private final TipoCreditoRepository tipoCreditoRepository;
    private final SedeRepository sedeRepository;
    private final TipoCreditoService tipoCreditoService;

    @Override
    public SolicitudCreditoResponse registrarSolicitud(SolicitudCreditoRequest request) {
        Cliente cliente = clienteRepository.findById(request.getIdCliente())
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente", request.getIdCliente()));

        TipoCredito tipoCredito = tipoCreditoRepository.findById(request.getIdTipoCredito())
                .orElseThrow(() -> new RecursoNoEncontradoException("TipoCredito", request.getIdTipoCredito()));

        Sede sede = sedeRepository.findById(request.getIdSede())
                .orElseThrow(() -> new RecursoNoEncontradoException("Sede", request.getIdSede()));

        if (!sede.estaActiva()) {
            throw new ReglaNegocioException("La sede seleccionada no está activa. No se puede registrar la solicitud.");
        }

        // ================================================================
        // USO DEL MÉTODO validarCondiciones() en lugar de las validaciones individuales
        // ================================================================
        if (!tipoCreditoService.validarCondiciones(
                request.getIdTipoCredito(),
                request.getMontoSolicitado(),
                request.getPlazoMeses()
        )) {
            throw new ReglaNegocioException(
                    "El monto S/" + request.getMontoSolicitado() +
                            " o el plazo de " + request.getPlazoMeses() +
                            " meses no están permitidos para el tipo de crédito: " + tipoCredito.getNombre()
            );
        }

        SolicitudCredito solicitud = new SolicitudCredito();
        solicitud.setMontoSolicitado(request.getMontoSolicitado());
        solicitud.setPlazoMeses(request.getPlazoMeses());
        solicitud.setMotivo(request.getMotivo());
        solicitud.setCliente(cliente);
        solicitud.setTipoCredito(tipoCredito);
        solicitud.setSede(sede);
        solicitud.registrar();

        return mapToResponse(solicitudCreditoRepository.save(solicitud));
    }

    @Override
    public SolicitudCreditoResponse obtenerSolicitudPorId(Long id) {
        return mapToResponse(
                solicitudCreditoRepository.findById(id)
                        .orElseThrow(() -> new RecursoNoEncontradoException("SolicitudCredito", id)));
    }

    @Override
    public List<SolicitudCreditoResponse> listarSolicitudesPorEstado(String estado) {
        EstadoSolicitud estadoEnum;
        try {
            estadoEnum = EstadoSolicitud.valueOf(estado.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new EstadoInvalidoException("EstadoSolicitud", estado);
        }

        return solicitudCreditoRepository.findByEstadoSolicitud(estadoEnum)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<SolicitudCreditoResponse> listarSolicitudesPorCliente(Long idCliente) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente", idCliente));

        return solicitudCreditoRepository.findByCliente(cliente)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public SolicitudCreditoResponse cambiarEstadoSolicitud(Long id, String estado) {
        SolicitudCredito solicitud = solicitudCreditoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("SolicitudCredito", id));

        EstadoSolicitud estadoEnum;
        try {
            estadoEnum = EstadoSolicitud.valueOf(estado.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new EstadoInvalidoException("EstadoSolicitud", estado);
        }

        if (solicitud.estaAprobada() && EstadoSolicitud.PENDIENTE.equals(estadoEnum)) {
            throw new ReglaNegocioException("No se puede revertir una solicitud aprobada a PENDIENTE");
        }
        if (solicitud.estaRechazada() && EstadoSolicitud.PENDIENTE.equals(estadoEnum)) {
            throw new ReglaNegocioException("No se puede revertir una solicitud rechazada a PENDIENTE");
        }

        throw new ReglaNegocioException(
                "El cambio genérico de estado está deshabilitado. "
                        + "Registre la decisión mediante el proceso de evaluación.");
    }

    private SolicitudCreditoResponse mapToResponse(SolicitudCredito solicitud) {
        SolicitudCreditoResponse response = new SolicitudCreditoResponse();
        response.setIdSolicitud(solicitud.getIdSolicitud());
        response.setFechaSolicitud(solicitud.getFechaSolicitud());
        response.setMontoSolicitado(DecimalUtils.toDouble(solicitud.getMontoSolicitado()));
        response.setPlazoMeses(solicitud.getPlazoMeses());
        response.setMotivo(solicitud.getMotivo());
        response.setEstadoSolicitud(solicitud.getEstadoSolicitud().name());
        response.setNombreCliente(solicitud.getCliente().getNombreCompleto());
        response.setTipoCredito(solicitud.getTipoCredito().getNombre());
        response.setSede(solicitud.getSede().getNombre());
        return response;
    }
}