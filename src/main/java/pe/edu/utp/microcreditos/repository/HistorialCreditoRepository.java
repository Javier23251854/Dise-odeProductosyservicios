package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.HistorialCredito;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HistorialCreditoRepository
        extends JpaRepository<HistorialCredito, Long> {

    List<HistorialCredito>
    findByClienteOrderByFechaConsultaDesc(
            Cliente cliente
    );

    Optional<HistorialCredito>
    findTopByClienteOrderByFechaConsultaDesc(
            Cliente cliente
    );

    boolean
    existsByClienteAndEntidadConsultadaIgnoreCaseAndFechaConsulta(
            Cliente cliente,
            String entidadConsultada,
            LocalDate fechaConsulta
    );
}
