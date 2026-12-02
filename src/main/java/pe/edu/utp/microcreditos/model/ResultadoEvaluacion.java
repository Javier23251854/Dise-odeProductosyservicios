package pe.edu.utp.microcreditos.model;

import pe.edu.utp.microcreditos.config.TimeConfig;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.DecisionEvaluacion;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "resultado_evaluacion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResultadoEvaluacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_resultado")
    private Long idResultado;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision", nullable = false, length = 30)
    private DecisionEvaluacion decision;

    @Column(name = "motivo_decision", length = 250)
    private String motivoDecision;

    @Column(name = "monto_aprobado", precision = 15, scale = 2)
    private BigDecimal montoAprobado;

    @Column(name = "tasa_interes_aprobada")
    private Double tasaInteresAprobada;

    @Column(name = "plazo_aprobado_meses")
    private Integer plazoAprobadoMeses;

    @Column(name = "fecha_resultado", nullable = false)
    private LocalDate fechaResultado;

    @OneToOne
    @JoinColumn(name = "id_evaluacion", nullable = false, unique = true)
    private EvaluacionCredito evaluacionCredito;

    public void setMontoAprobado(BigDecimal montoAprobado) {
        this.montoAprobado = DecimalUtils.money(montoAprobado);
    }

    public void setMontoAprobado(Double montoAprobado) {
        this.montoAprobado = DecimalUtils.money(montoAprobado);
    }

    public void aprobar(Double montoAprobado,
                        Double tasaInteresAprobada,
                        Integer plazoAprobadoMeses,
                        String motivoDecision) {
        aprobar(
                DecimalUtils.money(montoAprobado),
                tasaInteresAprobada,
                plazoAprobadoMeses,
                motivoDecision
        );
    }

    public void aprobar(BigDecimal montoAprobado,
                        Double tasaInteresAprobada,
                        Integer plazoAprobadoMeses,
                        String motivoDecision) {
        if (montoAprobado == null || montoAprobado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto aprobado debe ser mayor a cero");
        }
        if (tasaInteresAprobada == null || tasaInteresAprobada < 0) {
            throw new IllegalArgumentException("La tasa de interés aprobada no es válida");
        }
        if (plazoAprobadoMeses == null || plazoAprobadoMeses <= 0) {
            throw new IllegalArgumentException("El plazo aprobado debe ser mayor a cero");
        }

        this.decision = DecisionEvaluacion.APROBADO;
        this.montoAprobado = DecimalUtils.money(montoAprobado);
        this.tasaInteresAprobada = tasaInteresAprobada;
        this.plazoAprobadoMeses = plazoAprobadoMeses;
        this.motivoDecision = motivoDecision;
        this.fechaResultado = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
    }

    public void rechazar(String motivoDecision) {
        this.decision = DecisionEvaluacion.RECHAZADO;
        this.montoAprobado = DecimalUtils.ZERO_MONEY;
        this.tasaInteresAprobada = 0.0;
        this.plazoAprobadoMeses = 0;
        this.motivoDecision = motivoDecision;
        this.fechaResultado = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
    }

    public boolean esAprobado() {
        return DecisionEvaluacion.APROBADO.equals(this.decision);
    }
}
