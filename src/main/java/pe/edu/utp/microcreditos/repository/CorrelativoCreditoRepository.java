package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.CorrelativoCredito;

public interface CorrelativoCreditoRepository
        extends JpaRepository<CorrelativoCredito, Long> {
}
