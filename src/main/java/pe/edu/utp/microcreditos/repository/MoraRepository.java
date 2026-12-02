package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;

import java.util.Optional;

public interface MoraRepository extends JpaRepository<Mora, Long> {

    Optional<Mora> findByCuota(Cuota cuota);
}