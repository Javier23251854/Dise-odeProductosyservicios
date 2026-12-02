package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;
import pe.edu.utp.microcreditos.record.SolicitudCreditoResponse;

import java.util.List;

public interface SolicitudCreditoService {

    SolicitudCreditoResponse registrarSolicitud(SolicitudCreditoRequest request);

    SolicitudCreditoResponse obtenerSolicitudPorId(Long id);

    List<SolicitudCreditoResponse> listarSolicitudesPorEstado(String estado);

    List<SolicitudCreditoResponse> listarSolicitudesPorCliente(Long idCliente);

    SolicitudCreditoResponse cambiarEstadoSolicitud(Long id, String estado);
}