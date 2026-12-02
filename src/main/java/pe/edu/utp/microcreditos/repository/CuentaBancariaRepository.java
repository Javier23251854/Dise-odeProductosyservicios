package pe.edu.utp.microcreditos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.CuentaBancaria;

import java.util.List;
import java.util.Optional;

public interface CuentaBancariaRepository extends JpaRepository<CuentaBancaria, Long> {

    List<CuentaBancaria> findByCliente(Cliente cliente);

    Optional<CuentaBancaria> findByNumeroCuenta(String numeroCuenta);

    Optional<CuentaBancaria> findByCci(String cci);
}