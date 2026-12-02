package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.ContratoCredito;
import pe.edu.utp.microcreditos.model.Credito;

import java.util.Optional;

public interface ContratoCreditoRepository extends JpaRepository<ContratoCredito, Long> {

    Optional<ContratoCredito> findByCredito(Credito credito);
}