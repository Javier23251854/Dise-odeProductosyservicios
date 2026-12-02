package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Dni;

import java.util.Optional;

public interface DniRepository extends JpaRepository<Dni, Long> {

    Optional<Dni> findByNumeroDni(String numeroDni);
}