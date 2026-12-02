package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;

import java.time.LocalDate;
import java.util.List;

public interface CuotaRepository extends JpaRepository<Cuota, Long> {

    List<Cuota> findByCronogramaPago(CronogramaPago cronogramaPago);

    List<Cuota> findByEstadoCuota(EstadoCuota estadoCuota);

    List<Cuota> findByFechaVencimientoBeforeAndEstadoCuota(
            LocalDate fechaVencimiento,
            EstadoCuota estadoCuota
    );

    /**
     * Busca las cuotas cuya fecha de vencimiento ya pasó y cuyo estado
     * se encuentra dentro de la lista indicada.
     * Se utiliza para procesar mora tanto en cuotas pendientes como en
     * cuotas vencidas o con pagos parciales.
     */
    List<Cuota> findByFechaVencimientoBeforeAndEstadoCuotaIn(
            LocalDate fechaVencimiento,
            List<EstadoCuota> estadosCuota
    );

    List<Cuota> findByFechaVencimientoAndEstadoCuota(
            LocalDate fechaVencimiento,
            EstadoCuota estadoCuota
    );
}
