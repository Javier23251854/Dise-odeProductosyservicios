package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.Desembolso;

import java.util.Optional;

public interface DesembolsoRepository extends JpaRepository<Desembolso, Long> {

    Optional<Desembolso> findByCredito(Credito credito);

    Optional<Desembolso> findByNumeroOperacion(String numeroOperacion);
}