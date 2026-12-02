package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.EvaluacionCredito;
import pe.edu.utp.microcreditos.model.ResultadoEvaluacion;

import java.util.Optional;

public interface ResultadoEvaluacionRepository extends JpaRepository<ResultadoEvaluacion, Long> {

    Optional<ResultadoEvaluacion> findByEvaluacionCredito(EvaluacionCredito evaluacionCredito);
}