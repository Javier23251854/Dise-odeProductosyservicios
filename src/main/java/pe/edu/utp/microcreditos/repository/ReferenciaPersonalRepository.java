package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.ReferenciaPersonal;

import java.util.List;

public interface ReferenciaPersonalRepository extends JpaRepository<ReferenciaPersonal, Long> {
    List<ReferenciaPersonal> findByCliente(Cliente cliente);
}