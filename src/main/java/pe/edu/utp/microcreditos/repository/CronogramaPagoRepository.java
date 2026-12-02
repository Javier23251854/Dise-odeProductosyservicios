package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;

import java.util.List;
import java.util.Optional;

public interface CronogramaPagoRepository
        extends JpaRepository<CronogramaPago, Long> {

    boolean existsByCredito(Credito credito);

    Optional<CronogramaPago> findTopByCreditoOrderByIdCronogramaDesc(
            Credito credito
    );

    Optional<CronogramaPago>
    findFirstByCreditoAndEstadoCronogramaOrderByIdCronogramaDesc(
            Credito credito,
            EstadoCronograma estadoCronograma
    );

    List<CronogramaPago> findByCreditoOrderByIdCronogramaDesc(
            Credito credito
    );
}