
package pe.edu.utp.microcreditos.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Direccion;

import java.util.List;

public interface DireccionRepository extends JpaRepository<Direccion, Long> {
    List<Direccion> findByCliente(Cliente cliente);
}