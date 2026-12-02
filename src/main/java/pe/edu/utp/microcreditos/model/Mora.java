package pe.edu.utp.microcreditos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.model.enums.EstadoMora;
import pe.edu.utp.microcreditos.patron.strategy.EstrategiaCalculoMora;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "mora")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Mora {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_mora")
    private Long idMora;

    @Version
    @Column(name = "version_registro", nullable = false)
    private Long version;

    @Column(name = "dias_atraso", nullable = false)
    private Integer diasAtraso;

    @Column(
            name = "monto_mora",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal montoMora;

    @Column(name = "fecha_calculo", nullable = false)
    private LocalDate fechaCalculo;

    @jakarta.persistence.Enumerated(
            jakarta.persistence.EnumType.STRING
    )
    @Column(
            name = "estado_mora",
            nullable = false,
            length = 30
    )
    private EstadoMora estadoMora;

    @OneToOne
    @JoinColumn(
            name = "id_cuota",
            nullable = false,
            unique = true
    )
    private Cuota cuota;

    @Transient
    private EstrategiaCalculoMora estrategiaCalculoMora;

    public void setMontoMora(BigDecimal montoMora) {
        this.montoMora =
                DecimalUtils.money(montoMora);
    }

    public void setMontoMora(Double montoMora) {
        this.montoMora =
                DecimalUtils.money(montoMora);
    }

    public void setEstrategiaCalculoMora(
            EstrategiaCalculoMora estrategia) {

        if (estrategia == null) {
            throw new IllegalArgumentException(
                    "La estrategia de cálculo de mora "
                            + "no puede ser nula"
            );
        }

        this.estrategiaCalculoMora = estrategia;
    }

    public void calcularMora() {
        calcularMora(
                LocalDate.now(TimeConfig.ZONA_NEGOCIO)
        );
    }

    public void calcularMora(LocalDate fechaProceso) {
        if (cuota == null
                || cuota.getFechaVencimiento() == null) {

            throw new IllegalArgumentException(
                    "La mora debe estar asociada "
                            + "a una cuota válida"
            );
        }

        if (fechaProceso == null) {
            throw new IllegalArgumentException(
                    "La fecha de cálculo es obligatoria"
            );
        }

        if (!cuota.estaVencida(fechaProceso)) {
            throw new IllegalStateException(
                    "No corresponde generar mora "
                            + "para una cuota no vencida"
            );
        }

        if (estrategiaCalculoMora == null) {
            throw new IllegalStateException(
                    "Debe asignarse una estrategia "
                            + "antes de calcular mora"
            );
        }

        long dias = ChronoUnit.DAYS.between(
                cuota.getFechaVencimiento(),
                fechaProceso
        );

        this.diasAtraso = Math.toIntExact(dias);

        BigDecimal saldoPendiente =
                DecimalUtils.zeroIfNull(
                        cuota.getSaldoPendiente()
                );

        this.montoMora = DecimalUtils.money(
                estrategiaCalculoMora.calcular(
                        saldoPendiente,
                        diasAtraso
                )
        );

        this.fechaCalculo = fechaProceso;
        this.estadoMora = EstadoMora.GENERADA;
    }

    public void marcarPagada() {
        validarEstadoGenerado(
                "Solo una mora generada puede marcarse pagada"
        );

        this.estadoMora = EstadoMora.PAGADA;
    }

    public void condonar() {
        validarEstadoGenerado(
                "Solo una mora generada puede condonarse"
        );

        this.estadoMora = EstadoMora.CONDONADA;
    }

    /**
     * Cierra la mora porque su importe fue incorporado al nuevo
     * cronograma de una reprogramación.
     */
    public void marcarReprogramada() {
        validarEstadoGenerado(
                "Solo una mora generada puede reprogramarse"
        );

        this.estadoMora = EstadoMora.REPROGRAMADA;
    }

    public boolean estaGenerada() {
        return EstadoMora.GENERADA.equals(
                this.estadoMora
        );
    }

    public boolean estaPagada() {
        return EstadoMora.PAGADA.equals(
                this.estadoMora
        );
    }

    public boolean estaCondonada() {
        return EstadoMora.CONDONADA.equals(
                this.estadoMora
        );
    }

    public boolean estaReprogramada() {
        return EstadoMora.REPROGRAMADA.equals(
                this.estadoMora
        );
    }

    public boolean estaCerrada() {
        return estaPagada()
                || estaCondonada()
                || estaReprogramada();
    }

    private void validarEstadoGenerado(
            String mensaje) {

        if (!estaGenerada()) {
            throw new IllegalStateException(mensaje);
        }
    }
}
