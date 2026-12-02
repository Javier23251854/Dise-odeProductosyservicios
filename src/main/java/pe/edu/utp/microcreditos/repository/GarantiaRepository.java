package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.Garantia;

import java.util.List;

public interface GarantiaRepository extends JpaRepository<Garantia, Long> {
    List<Garantia> findByCredito(Credito credito);
}