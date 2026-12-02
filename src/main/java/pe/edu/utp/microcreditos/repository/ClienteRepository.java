package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cliente;

import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    Optional<Cliente> findByCodigoCliente(String codigoCliente);

    Optional<Cliente> findByCorreo(String correo);

    Optional<Cliente> findByTelefono(String telefono);
}
