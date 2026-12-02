package pe.edu.utp.microcreditos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

/**
 * Reserva un correlativo único para la numeración empresarial de los créditos.
 * Cada fila representa un número consumido. El valor se obtiene mediante
 * una columna IDENTITY administrada por la base de datos, por lo que dos
 * transacciones concurrentes no pueden obtener el mismo correlativo.
 */
@Getter
@Entity
@Table(name = "correlativo_credito")
public class CorrelativoCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_correlativo", updatable = false, nullable = false)
    private Long idCorrelativo;

    public CorrelativoCredito() {
        // Constructor requerido por JPA y usado para reservar un correlativo.
    }

}
