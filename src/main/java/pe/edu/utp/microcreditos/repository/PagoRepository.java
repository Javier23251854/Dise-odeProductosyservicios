package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Pago;

import java.time.LocalDate;
import java.util.List;

public interface PagoRepository
        extends JpaRepository<Pago, Long> {

    boolean existsByNumeroOperacion(
            String numeroOperacion
    );

    List<Pago> findByCuota(Cuota cuota);

    List<Pago> findByFechaPagoBetween(
            LocalDate fechaInicio,
            LocalDate fechaFin
    );
}
