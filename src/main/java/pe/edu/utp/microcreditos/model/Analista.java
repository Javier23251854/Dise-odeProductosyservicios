package pe.edu.utp.microcreditos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoAnalista;

/**
 * Analista de crédito encargado de evaluar las solicitudes.
 * Contiene información personal, código de empleado, correo y estado (ACTIVO/INACTIVO).
 * Solo los analistas activos pueden realizar evaluaciones.
 */
@Entity
@Table(name = "analista")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Analista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_analista")
    private Long idAnalista;

    @Column(name = "codigo_empleado", nullable = false, unique = true, length = 20)
    private String codigoEmpleado;

    @Column(name = "nombres", nullable = false, length = 100)
    private String nombres;

    @Column(name = "apellidos", nullable = false, length = 100)
    private String apellidos;

    @Column(name = "correo", nullable = false, unique = true, length = 120)
    private String correo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_analista", nullable = false, length = 30)
    private EstadoAnalista estadoAnalista;

    /**
     * Cambia el estado del analista (ACTIVO o INACTIVO).
     *
     * @param nuevoEstado nuevo estado
     */
    public void cambiarEstado(EstadoAnalista nuevoEstado) {
        if (nuevoEstado == null) {
            throw new IllegalArgumentException("El estado del analista es obligatorio");
        }
        this.estadoAnalista = nuevoEstado;
    }

    /**
     * Verifica si el analista está activo.
     *
     * @return true si está en estado ACTIVO
     */
    public boolean estaActivo() {
        return EstadoAnalista.ACTIVO.equals(this.estadoAnalista);
    }

    /**
     * Devuelve el nombre completo (nombres + apellidos).
     *
     * @return nombre completo
     */
    public String getNombreCompleto() {
        return this.nombres + " " + this.apellidos;
    }

    /**
     * Actualiza los datos personales del analista.
     * Valida que los campos no estén vacíos y que el correo sea válido.
     *
     * @param nombres nuevos nombres
     * @param apellidos nuevos apellidos
     * @param correo nuevo correo
     */
    public void actualizarDatos(String nombres, String apellidos, String correo) {
        if (nombres == null || nombres.isBlank()) {
            throw new IllegalArgumentException("Los nombres del analista son obligatorios");
        }
        if (apellidos == null || apellidos.isBlank()) {
            throw new IllegalArgumentException("Los apellidos del analista son obligatorios");
        }
        if (correo == null || correo.isBlank() || !correo.contains("@")) {
            throw new IllegalArgumentException("El correo del analista no es válido");
        }

        this.nombres = nombres;
        this.apellidos = apellidos;
        this.correo = correo;
    }
}