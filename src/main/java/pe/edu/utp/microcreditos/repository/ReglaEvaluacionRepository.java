package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.ReglaEvaluacion;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;

import java.util.List;
import java.util.Optional;

public interface ReglaEvaluacionRepository extends JpaRepository<ReglaEvaluacion, Long> {

    List<ReglaEvaluacion> findByTipoCredito(TipoCredito tipoCredito);

    Optional<ReglaEvaluacion> findByTipoCreditoAndEstadoRegla(TipoCredito tipoCredito, EstadoRegla estadoRegla);
}