package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Empleo;

import java.util.List;

public interface EmpleoRepository extends JpaRepository<Empleo, Long> {
    List<Empleo> findByCliente(Cliente cliente);
}