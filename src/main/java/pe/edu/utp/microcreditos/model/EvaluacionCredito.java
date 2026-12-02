package pe.edu.utp.microcreditos.model;

import pe.edu.utp.microcreditos.config.TimeConfig;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "evaluacion_credito")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EvaluacionCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_evaluacion")
    private Long idEvaluacion;

    @Column(name = "fecha_evaluacion", nullable = false)
    private LocalDate fechaEvaluacion;

    @Column(name = "ingreso_validado", nullable = false, precision = 15, scale = 2)
    private BigDecimal ingresoValidado;

    @Column(name = "egreso_estimado", nullable = false, precision = 15, scale = 2)
    private BigDecimal egresoEstimado;

    @Column(name = "capacidad_pago", precision = 15, scale = 2)
    private BigDecimal capacidadPago;

    @Column(name = "puntaje_riesgo")
    private Integer puntajeRiesgo;

    @Column(name = "observacion", length = 250)
    private String observacion;

    @OneToOne
    @JoinColumn(name = "id_solicitud", nullable = false, unique = true)
    private SolicitudCredito solicitudCredito;

    @ManyToOne
    @JoinColumn(name = "id_analista", nullable = false)
    private Analista analista;

    public void setIngresoValidado(BigDecimal ingresoValidado) {
        this.ingresoValidado = DecimalUtils.money(ingresoValidado);
    }

    public void setIngresoValidado(Double ingresoValidado) {
        this.ingresoValidado = DecimalUtils.money(ingresoValidado);
    }

    public void setEgresoEstimado(BigDecimal egresoEstimado) {
        this.egresoEstimado = DecimalUtils.money(egresoEstimado);
    }

    public void setEgresoEstimado(Double egresoEstimado) {
        this.egresoEstimado = DecimalUtils.money(egresoEstimado);
    }

    public void setCapacidadPago(BigDecimal capacidadPago) {
        this.capacidadPago = DecimalUtils.money(capacidadPago);
    }

    public void setCapacidadPago(Double capacidadPago) {
        this.capacidadPago = DecimalUtils.money(capacidadPago);
    }

    public void iniciarEvaluacion() {
        if (solicitudCredito == null) {
            throw new IllegalArgumentException("La evaluación debe estar asociada a una solicitud");
        }
        if (analista == null) {
            throw new IllegalArgumentException("La evaluación debe tener un analista asignado");
        }
        this.fechaEvaluacion = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
    }

    public void calcularCapacidadPago() {
        if (ingresoValidado == null || egresoEstimado == null) {
            throw new IllegalArgumentException(
                    "No se puede calcular la capacidad de pago sin ingreso y egreso"
            );
        }
        this.capacidadPago = DecimalUtils.money(
                ingresoValidado.subtract(egresoEstimado)
        );
    }

    public void asignarPuntaje(Integer puntajeRiesgo) {
        if (puntajeRiesgo == null || puntajeRiesgo < 0 || puntajeRiesgo > 100) {
            throw new IllegalArgumentException("El puntaje de riesgo debe estar entre 0 y 100");
        }
        this.puntajeRiesgo = puntajeRiesgo;
    }

    public boolean tieneCapacidadPositiva() {
        return capacidadPago != null
                && capacidadPago.compareTo(BigDecimal.ZERO) > 0;
    }

    public boolean puntajeAprobatorio(Integer minimo) {
        return puntajeRiesgo != null
                && minimo != null
                && puntajeRiesgo >= minimo;
    }
}
