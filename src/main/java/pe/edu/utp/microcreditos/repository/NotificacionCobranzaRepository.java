package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.NotificacionCobranza;
import pe.edu.utp.microcreditos.model.enums.EstadoNotificacion;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;

import java.time.LocalDate;
import java.util.List;

public interface NotificacionCobranzaRepository
        extends JpaRepository<NotificacionCobranza, Long> {

    List<NotificacionCobranza>
    findByClienteAndEstadoNotificacion(
            Cliente cliente,
            EstadoNotificacion estado
    );

    List<NotificacionCobranza>
    findByEstadoNotificacion(
            EstadoNotificacion estado
    );

    boolean
    existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
            Cuota cuota,
            TipoNotificacion tipoNotificacion,
            LocalDate fecha
    );
}
