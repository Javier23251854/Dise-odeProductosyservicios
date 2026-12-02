package pe.edu.utp.microcreditos.model;

import pe.edu.utp.microcreditos.config.TimeConfig;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Contrato legal de un crédito aprobado.
 * Contiene número de contrato, fechas de inicio y fin, condiciones y referencia al crédito.
 * Permite verificar si el contrato está vigente.
 */
@Entity
@Table(name = "contrato_credito")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ContratoCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_contrato")
    private Long idContrato;

    @Column(name = "numero_contrato", nullable = false, unique = true, length = 30)
    private String numeroContrato;

    @Column(name = "fecha_contrato", nullable = false)
    private LocalDate fechaContrato;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio;

    @Column(name = "fecha_fin", nullable = false)
    private LocalDate fechaFin;

    @Column(name = "condiciones", nullable = false, length = 500)
    private String condiciones;

    @OneToOne
    @JoinColumn(name = "id_credito", nullable = false, unique = true)
    private Credito credito;

    /**
     * Genera el contrato con los datos proporcionados.
     * Asigna la fecha actual como fecha de contrato.
     *
     * @param numeroContrato número único del contrato
     * @param fechaInicio fecha de inicio del contrato
     * @param fechaFin fecha de fin del contrato
     * @param condiciones condiciones del contrato
     */
    public void generarContrato(String numeroContrato, LocalDate fechaInicio,
                                LocalDate fechaFin, String condiciones) {
        if (credito == null) {
            throw new IllegalArgumentException("El contrato debe estar asociado a un crédito");
        }
        if (numeroContrato == null || numeroContrato.isBlank()) {
            throw new IllegalArgumentException("El número de contrato es obligatorio");
        }
        if (condiciones == null || condiciones.isBlank()) {
            throw new IllegalArgumentException("Las condiciones del contrato son obligatorias");
        }
        if (fechaInicio == null || fechaFin == null || fechaFin.isBefore(fechaInicio)) {
            throw new IllegalArgumentException("Las fechas de inicio y fin del contrato no son válidas");
        }

        this.numeroContrato = numeroContrato;
        this.fechaContrato = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
        this.fechaInicio = fechaInicio;
        this.fechaFin = fechaFin;
        this.condiciones = condiciones;
    }

    /**
     * Verifica si el contrato está vigente (fecha actual dentro del rango).
     *
     * @return true si la fecha actual está entre fechaInicio y fechaFin
     */
    public boolean estaVigente() {
        LocalDate hoy = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
        return !hoy.isBefore(fechaInicio) && !hoy.isAfter(fechaFin);
    }
}