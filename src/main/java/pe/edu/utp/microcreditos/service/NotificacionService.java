package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.NotificacionRequest;
import pe.edu.utp.microcreditos.record.NotificacionResponse;

import java.util.List;

public interface NotificacionService {

    NotificacionResponse enviarNotificacion(NotificacionRequest request);

    void generarNotificacionesProgramadas();


    void ejecutarSchedulerManual();

    List<NotificacionResponse> listarPorCliente(Long idCliente);
    List<NotificacionResponse> listarPorEstado(String estado);
}