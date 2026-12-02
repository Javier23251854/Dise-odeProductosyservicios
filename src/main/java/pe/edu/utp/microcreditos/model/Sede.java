package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoSede;

/**
 * Sede física donde se realizan las operaciones de la entidad financiera.
 * Contiene nombre, dirección, teléfono, distrito y estado (ACTIVA, INACTIVA, EN_MANTENIMIENTO).
 * Solo las sedes activas pueden recibir solicitudes de crédito.
 */
@Entity
@Table(name = "sede")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Sede {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_sede")
    private Long idSede;

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "direccion", nullable = false, length = 200)
    private String direccion;

    @Column(name = "telefono", nullable = false, length = 20)
    private String telefono;

    @Column(name = "distrito", nullable = false, length = 60)
    private String distrito;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_sede", nullable = false, length = 30)
    private EstadoSede estadoSede;

    /**
     * Cambia el estado de la sede.
     *
     * @param estadoSede nuevo estado
     */
    public void cambiarEstado(EstadoSede estadoSede) {
        if (estadoSede == null) {
            throw new IllegalArgumentException("El estado de la sede es obligatorio");
        }
        this.estadoSede = estadoSede;
    }

    /**
     * Verifica si la sede está activa.
     *
     * @return true si está en estado ACTIVA
     */
    public boolean estaActiva() {
        return EstadoSede.ACTIVA.equals(this.estadoSede);
    }
}