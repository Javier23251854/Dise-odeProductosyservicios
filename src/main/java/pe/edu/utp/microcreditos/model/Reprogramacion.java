package pe.edu.utp.microcreditos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.model.enums.EstadoReprogramacion;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "reprogramacion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Reprogramacion {

    private static final BigDecimal CIEN =
            BigDecimal.valueOf(100);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reprogramacion")
    private Long idReprogramacion;

    @Version
    @Column(name = "version_registro", nullable = false)
    private Long version;

    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDate fechaSolicitud;

    @Column(
            name = "motivo",
            nullable = false,
            length = 250
    )
    private String motivo;

    @Column(
            name = "nuevo_plazo_meses",
            nullable = false
    )
    private Integer nuevoPlazoMeses;

    @Column(
            name = "nueva_cuota_referencial",
            precision = 15,
            scale = 2
    )
    private BigDecimal nuevaCuotaReferencial;

    @Column(
            name = "monto_mora_reprogramada",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal montoMoraReprogramada;

    @Column(
            name = "monto_total_reprogramado",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal montoTotalReprogramado;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "estado_reprogramacion",
            nullable = false,
            length = 30
    )
    private EstadoReprogramacion
            estadoReprogramacion;

    @ManyToOne
    @JoinColumn(name = "id_credito", nullable = false)
    private Credito credito;

    public void setNuevaCuotaReferencial(
            BigDecimal valor) {

        this.nuevaCuotaReferencial =
                DecimalUtils.money(valor);
    }

    public void setNuevaCuotaReferencial(
            Double valor) {

        this.nuevaCuotaReferencial =
                DecimalUtils.money(valor);
    }

    public void setMontoMoraReprogramada(
            BigDecimal valor) {

        this.montoMoraReprogramada =
                DecimalUtils.money(valor);
    }

    public void setMontoMoraReprogramada(
            Double valor) {

        this.montoMoraReprogramada =
                DecimalUtils.money(valor);
    }

    public void setMontoTotalReprogramado(
            BigDecimal valor) {

        this.montoTotalReprogramado =
                DecimalUtils.money(valor);
    }

    public void setMontoTotalReprogramado(
            Double valor) {

        this.montoTotalReprogramado =
                DecimalUtils.money(valor);
    }

    public void registrarSolicitud() {
        validarDatosBase();

        this.fechaSolicitud =
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                );

        this.estadoReprogramacion =
                EstadoReprogramacion.PENDIENTE;

        actualizarProyeccion(
                DecimalUtils.ZERO_MONEY
        );
    }

    /**
     * Recalcula el total y la cuota referencial incluyendo las moras
     * que serán incorporadas al nuevo cronograma.
     */
    public void actualizarProyeccion(
            BigDecimal moraReprogramada) {

        if (credito == null
                || nuevoPlazoMeses == null
                || nuevoPlazoMeses <= 0) {

            throw new IllegalStateException(
                    "La reprogramación no tiene "
                            + "datos suficientes para proyectarse"
            );
        }

        BigDecimal saldo =
                DecimalUtils.zeroIfNull(
                        credito.getSaldoCapital()
                );

        BigDecimal tasa = BigDecimal.valueOf(
                credito.getTasaInteres() == null
                        ? 0.0
                        : credito.getTasaInteres()
        );

        BigDecimal interesNuevo =
                DecimalUtils.money(
                        saldo.multiply(tasa)
                                .divide(
                                        CIEN,
                                        DecimalUtils.MONEY_SCALE,
                                        DecimalUtils.MONEY_ROUNDING
                                )
                );

        BigDecimal mora =
                DecimalUtils.money(
                        DecimalUtils.zeroIfNull(
                                moraReprogramada
                        )
                );

        BigDecimal total =
                DecimalUtils.money(
                        saldo.add(interesNuevo)
                                .add(mora)
                );

        this.montoMoraReprogramada = mora;
        this.montoTotalReprogramado = total;
        this.nuevaCuotaReferencial =
                total.divide(
                        BigDecimal.valueOf(
                                nuevoPlazoMeses
                        ),
                        DecimalUtils.MONEY_SCALE,
                        DecimalUtils.MONEY_ROUNDING
                );
    }

    public void aprobar() {
        if (!estaPendiente()) {
            throw new IllegalStateException(
                    "Solo se puede aprobar una "
                            + "reprogramación pendiente"
            );
        }

        this.estadoReprogramacion =
                EstadoReprogramacion.APROBADA;
    }

    public void rechazar() {
        if (!estaPendiente()) {
            throw new IllegalStateException(
                    "Solo se puede rechazar una "
                            + "reprogramación pendiente"
            );
        }

        this.estadoReprogramacion =
                EstadoReprogramacion.RECHAZADA;
    }

    public boolean estaPendiente() {
        return EstadoReprogramacion.PENDIENTE
                .equals(this.estadoReprogramacion);
    }

    public boolean estaAprobada() {
        return EstadoReprogramacion.APROBADA
                .equals(this.estadoReprogramacion);
    }

    public boolean estaRechazada() {
        return EstadoReprogramacion.RECHAZADA
                .equals(this.estadoReprogramacion);
    }

    private void validarDatosBase() {
        if (credito == null) {
            throw new IllegalArgumentException(
                    "La reprogramación debe estar "
                            + "asociada a un crédito"
            );
        }

        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException(
                    "El motivo de la reprogramación "
                            + "es obligatorio"
            );
        }

        if (nuevoPlazoMeses == null
                || nuevoPlazoMeses <= 0
                || nuevoPlazoMeses > 120) {

            throw new IllegalArgumentException(
                    "El nuevo plazo debe estar "
                            + "entre 1 y 120 meses"
            );
        }

        if (!DecimalUtils.isPositive(
                credito.getSaldoCapital()
        )) {
            throw new IllegalArgumentException(
                    "El crédito debe mantener "
                            + "saldo pendiente"
            );
        }
    }
}
