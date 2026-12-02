package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.ReprogramacionRequest;
import pe.edu.utp.microcreditos.record.ReprogramacionResponse;

import java.util.List;

public interface ReprogramacionService {

    ReprogramacionResponse solicitarReprogramacion(
            ReprogramacionRequest request
    );

    ReprogramacionResponse aprobarReprogramacion(
            Long idReprogramacion
    );

    ReprogramacionResponse rechazarReprogramacion(
            Long idReprogramacion
    );

    ReprogramacionResponse obtenerPorId(
            Long idReprogramacion
    );

    List<ReprogramacionResponse> listarPorEstado(
            String estado
    );

    List<ReprogramacionResponse> listarPorCredito(
            Long idCredito
    );
}
