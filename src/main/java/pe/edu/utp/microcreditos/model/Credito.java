package pe.edu.utp.microcreditos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Crédito generado a partir de una solicitud aprobada.
 */
@Entity
@Table(name = "credito")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Credito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_credito")
    private Long idCredito;

    @Version
    @Column(name = "version_registro", nullable = false)
    private Long version;

    @Column(
            name = "numero_credito",
            nullable = false,
            unique = true,
            updatable = false,
            length = 20
    )
    private String numeroCredito;

    @Column(name = "fecha_aprobacion", nullable = false)
    private LocalDate fechaAprobacion;

    @Column(
            name = "monto_aprobado",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal montoAprobado;

    @Column(name = "tasa_interes", nullable = false)
    private Double tasaInteres;

    @Column(name = "plazo_meses", nullable = false)
    private Integer plazoMeses;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "estado_credito",
            nullable = false,
            length = 30
    )
    private EstadoCredito estadoCredito;

    @Column(
            name = "saldo_capital",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal saldoCapital;

    @OneToOne
    @JoinColumn(
            name = "id_solicitud",
            nullable = false,
            unique = true
    )
    private SolicitudCredito solicitudCredito;

    public void setMontoAprobado(
            BigDecimal montoAprobado) {

        this.montoAprobado =
                DecimalUtils.money(montoAprobado);
    }

    public void setMontoAprobado(Double montoAprobado) {
        this.montoAprobado =
                DecimalUtils.money(montoAprobado);
    }

    public void setSaldoCapital(
            BigDecimal saldoCapital) {

        this.saldoCapital =
                DecimalUtils.money(saldoCapital);
    }

    public void setSaldoCapital(Double saldoCapital) {
        this.saldoCapital =
                DecimalUtils.money(saldoCapital);
    }

    public void desembolsar() {
        if (!EstadoCredito.APROBADO.equals(
                this.estadoCredito
        )) {
            throw new IllegalStateException(
                    "Solo se puede desembolsar "
                            + "un crédito aprobado"
            );
        }

        this.estadoCredito =
                EstadoCredito.DESEMBOLSADO;
    }

    /**
     * Modifica el plazo y deja el crédito dentro del flujo activo
     * de reprogramación.
     */
    public void reprogramar(Integer nuevoPlazoMeses) {
        if (!estaActivo()) {
            throw new IllegalStateException(
                    "Solo se puede reprogramar un crédito "
                            + "desembolsado o previamente reprogramado"
            );
        }

        if (nuevoPlazoMeses == null
                || nuevoPlazoMeses <= 0
                || nuevoPlazoMeses > 120) {

            throw new IllegalArgumentException(
                    "El nuevo plazo debe estar entre 1 y 120 meses"
            );
        }

        if (!DecimalUtils.isPositive(saldoCapital)) {
            throw new IllegalStateException(
                    "No se puede reprogramar un crédito "
                            + "sin saldo pendiente"
            );
        }

        this.plazoMeses = nuevoPlazoMeses;
        this.estadoCredito =
                EstadoCredito.REPROGRAMADO;
    }

    public void cambiarEstado(
            EstadoCredito estadoCredito) {

        if (estadoCredito == null) {
            throw new IllegalArgumentException(
                    "El estado del crédito es obligatorio"
            );
        }

        this.estadoCredito = estadoCredito;
    }

    public void cambiarEstado(String estado) {
        if (estado == null || estado.isBlank()) {
            throw new IllegalArgumentException(
                    "El estado no puede ser nulo o vacío"
            );
        }

        this.estadoCredito = EstadoCredito.valueOf(
                estado.toUpperCase()
        );
    }

    public void actualizarSaldo(Double saldoCapital) {
        actualizarSaldo(
                DecimalUtils.money(saldoCapital)
        );
    }

    public void actualizarSaldo(
            BigDecimal saldoCapital) {

        if (saldoCapital == null
                || DecimalUtils.isNegative(
                saldoCapital
        )) {

            throw new IllegalArgumentException(
                    "El saldo capital no puede "
                            + "ser nulo ni negativo"
            );
        }

        this.saldoCapital =
                DecimalUtils.money(saldoCapital);

        /*
         * Tanto un crédito desembolsado como uno reprogramado
         * debe cerrar cuando ya no mantiene saldo.
         */
        if (DecimalUtils.isZero(
                this.saldoCapital
        ) && estaActivo()) {

            this.estadoCredito =
                    EstadoCredito.CANCELADO;
        }
    }

    public boolean estaDesembolsado() {
        return EstadoCredito.DESEMBOLSADO.equals(
                this.estadoCredito
        );
    }

    public boolean estaReprogramado() {
        return EstadoCredito.REPROGRAMADO.equals(
                this.estadoCredito
        );
    }

    public boolean estaCancelado() {
        return EstadoCredito.CANCELADO.equals(
                this.estadoCredito
        );
    }

    public boolean estaActivo() {
        return estaDesembolsado()
                || estaReprogramado();
    }
}
