package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Analista;

import java.util.Optional;

public interface AnalistaRepository extends JpaRepository<Analista, Long> {

    Optional<Analista> findByCodigoEmpleado(String codigoEmpleado);

    Optional<Analista> findByCorreo(String correo);
}