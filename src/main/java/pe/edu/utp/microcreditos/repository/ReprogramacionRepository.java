package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.Reprogramacion;
import pe.edu.utp.microcreditos.model.enums.EstadoReprogramacion;

import java.util.List;

public interface ReprogramacionRepository
        extends JpaRepository<Reprogramacion, Long> {

    List<Reprogramacion>
    findByCreditoOrderByFechaSolicitudDesc(
            Credito credito
    );

    List<Reprogramacion>
    findByEstadoReprogramacion(
            EstadoReprogramacion estadoReprogramacion
    );

    boolean existsByCreditoAndEstadoReprogramacion(
            Credito credito,
            EstadoReprogramacion estadoReprogramacion
    );
}
