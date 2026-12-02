package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.TipoCredito;

import java.util.Optional;

public interface TipoCreditoRepository extends JpaRepository<TipoCredito, Long> {

    Optional<TipoCredito> findByNombre(String nombre);
}
