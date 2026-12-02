package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;

@Entity
@Table(name = "regla_evaluacion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReglaEvaluacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_regla_evaluacion")
    private Long idReglaEvaluacion;

    @Column(name = "nombre_regla", nullable = false, length = 100)
    private String nombreRegla;

    @Column(name = "descripcion", nullable = false, length = 250)
    private String descripcion;

    @Column(name = "ingreso_minimo", precision = 15, scale = 2)
    private BigDecimal ingresoMinimo;

    @Column(name = "puntaje_minimo")
    private Integer puntajeMinimo;

    @Column(name = "deuda_maxima_permitida", precision = 15, scale = 2)
    private BigDecimal deudaMaximaPermitida;

    @Column(name = "edad_minima")
    private Integer edadMinima;

    @Column(name = "edad_maxima")
    private Integer edadMaxima;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_regla", nullable = false, length = 30)
    private EstadoRegla estadoRegla;

    @ManyToOne
    @JoinColumn(name = "id_tipo_credito", nullable = false)
    private TipoCredito tipoCredito;

    public void setIngresoMinimo(BigDecimal ingresoMinimo) {
        this.ingresoMinimo = DecimalUtils.money(ingresoMinimo);
    }

    public void setIngresoMinimo(Double ingresoMinimo) {
        this.ingresoMinimo = DecimalUtils.money(ingresoMinimo);
    }

    public void setDeudaMaximaPermitida(BigDecimal deudaMaximaPermitida) {
        this.deudaMaximaPermitida = DecimalUtils.money(deudaMaximaPermitida);
    }

    public void setDeudaMaximaPermitida(Double deudaMaximaPermitida) {
        this.deudaMaximaPermitida = DecimalUtils.money(deudaMaximaPermitida);
    }

    public boolean estaActiva() {
        return EstadoRegla.ACTIVA.equals(this.estadoRegla);
    }

    public boolean cumpleIngresoMinimo(Double ingreso) {
        return cumpleIngresoMinimo(DecimalUtils.money(ingreso));
    }

    public boolean cumpleIngresoMinimo(BigDecimal ingreso) {
        if (!estaActiva()) {
            return true;
        }
        return ingreso != null
                && ingresoMinimo != null
                && ingreso.compareTo(ingresoMinimo) >= 0;
    }

    public boolean cumplePuntajeMinimo(Integer puntaje) {
        if (!estaActiva()) {
            return true;
        }
        return puntaje != null
                && puntajeMinimo != null
                && puntaje >= puntajeMinimo;
    }

    public boolean cumpleDeudaMaxima(Double deuda) {
        return cumpleDeudaMaxima(DecimalUtils.money(deuda));
    }

    public boolean cumpleDeudaMaxima(BigDecimal deuda) {
        if (!estaActiva()) {
            return true;
        }
        return deuda != null
                && deudaMaximaPermitida != null
                && deuda.compareTo(deudaMaximaPermitida) <= 0;
    }

    public boolean cumpleRangoEdad(Integer edad) {
        if (!estaActiva()) {
            return true;
        }
        if (edad == null || edadMinima == null || edadMaxima == null) {
            return false;
        }
        return edad >= edadMinima && edad <= edadMaxima;
    }

    public boolean cumpleTodas(Double ingreso,
                               Integer puntaje,
                               Double deuda,
                               Integer edad) {
        return cumpleTodas(
                DecimalUtils.money(ingreso),
                puntaje,
                DecimalUtils.money(deuda),
                edad
        );
    }

    public boolean cumpleTodas(BigDecimal ingreso,
                               Integer puntaje,
                               BigDecimal deuda,
                               Integer edad) {
        return cumpleIngresoMinimo(ingreso)
                && cumplePuntajeMinimo(puntaje)
                && cumpleDeudaMaxima(deuda)
                && cumpleRangoEdad(edad);
    }
}
