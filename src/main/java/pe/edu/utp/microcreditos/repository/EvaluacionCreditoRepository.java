package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.EvaluacionCredito;
import pe.edu.utp.microcreditos.model.SolicitudCredito;

import java.util.Optional;

public interface EvaluacionCreditoRepository extends JpaRepository<EvaluacionCredito, Long> {

    Optional<EvaluacionCredito> findBySolicitudCredito(SolicitudCredito solicitudCredito);
}
