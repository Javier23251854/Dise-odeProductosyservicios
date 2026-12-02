package pe.edu.utp.microcreditos.model;

import lombok.AllArgsConstructor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cuota de un cronograma de pagos.
 * El pago acumulado se distribuye en el siguiente orden:
 * mora, interés y capital.
 */
@Entity
@Table(name = "cuota")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Cuota {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cuota")
    private Long idCuota;

    @Version
    @Column(name = "version_registro", nullable = false)
    private Long version;

    @Column(name = "numero_cuota", nullable = false)
    private Integer numeroCuota;

    @Column(name = "fecha_vencimiento", nullable = false)
    private LocalDate fechaVencimiento;

    @Column(
            name = "capital_programado",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal capitalProgramado;

    @Column(
            name = "interes_programado",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal interesProgramado;

    @Column(
            name = "mora_generada",
            precision = 15,
            scale = 2
    )
    private BigDecimal moraGenerada;

    @Column(
            name = "monto_pagado",
            precision = 15,
            scale = 2
    )
    private BigDecimal montoPagado;

    @Column(
            name = "saldo_pendiente",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal saldoPendiente;

    @jakarta.persistence.Enumerated(
            jakarta.persistence.EnumType.STRING
    )
    @Column(
            name = "estado_cuota",
            nullable = false,
            length = 30
    )
    private EstadoCuota estadoCuota;

    @ManyToOne
    @JoinColumn(name = "id_cronograma", nullable = false)
    private CronogramaPago cronogramaPago;

    public void setCapitalProgramado(
            BigDecimal capitalProgramado) {

        this.capitalProgramado =
                DecimalUtils.money(capitalProgramado);
    }

    public void setCapitalProgramado(Double value) {
        this.capitalProgramado =
                DecimalUtils.money(value);
    }

    public void setInteresProgramado(
            BigDecimal interesProgramado) {

        this.interesProgramado =
                DecimalUtils.money(interesProgramado);
    }

    public void setInteresProgramado(Double value) {
        this.interesProgramado =
                DecimalUtils.money(value);
    }

    public void setMoraGenerada(BigDecimal moraGenerada) {
        this.moraGenerada =
                DecimalUtils.money(moraGenerada);
    }

    public void setMoraGenerada(Double value) {
        this.moraGenerada =
                DecimalUtils.money(value);
    }

    public void setMontoPagado(BigDecimal montoPagado) {
        this.montoPagado =
                DecimalUtils.money(montoPagado);
    }

    public void setMontoPagado(Double value) {
        this.montoPagado =
                DecimalUtils.money(value);
    }

    public void setSaldoPendiente(
            BigDecimal saldoPendiente) {

        this.saldoPendiente =
                DecimalUtils.money(saldoPendiente);
    }

    public void setSaldoPendiente(Double value) {
        this.saldoPendiente =
                DecimalUtils.money(value);
    }

    public void inicializar() {
        validarComponentesProgramados();

        this.capitalProgramado =
                DecimalUtils.money(capitalProgramado);

        this.interesProgramado =
                DecimalUtils.money(interesProgramado);

        this.moraGenerada = DecimalUtils.money(
                DecimalUtils.zeroIfNull(moraGenerada)
        );

        this.montoPagado = DecimalUtils.money(
                DecimalUtils.zeroIfNull(montoPagado)
        );

        calcularSaldoPendiente();
        actualizarEstadoDespuesDePago();
    }

    public void registrarPago(Double monto) {
        registrarPago(DecimalUtils.money(monto));
    }

    public void registrarPago(BigDecimal monto) {
        if (estaReprogramada()) {
            throw new IllegalArgumentException(
                    "No se puede pagar una cuota perteneciente "
                            + "a un cronograma reprogramado"
            );
        }

        if (monto == null
                || monto.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalArgumentException(
                    "El monto del pago debe ser mayor a cero"
            );
        }

        if (saldoPendiente == null) {
            calcularSaldoPendiente();
        }

        if (!tieneSaldoPendiente()) {
            throw new IllegalArgumentException(
                    "La cuota ya se encuentra pagada"
            );
        }

        if (monto.compareTo(saldoPendiente) > 0) {
            throw new IllegalArgumentException(
                    "El monto pagado no puede exceder "
                            + "el saldo pendiente"
            );
        }

        this.montoPagado = DecimalUtils.money(
                DecimalUtils.zeroIfNull(this.montoPagado)
                        .add(monto)
        );

        calcularSaldoPendiente();
        actualizarEstadoDespuesDePago();
    }

    public void calcularSaldoPendiente() {
        BigDecimal totalProgramado =
                obtenerTotalProgramadoDecimal();

        BigDecimal totalPagado =
                DecimalUtils.zeroIfNull(montoPagado);

        BigDecimal nuevoSaldo =
                totalProgramado.subtract(totalPagado);

        if (nuevoSaldo.compareTo(BigDecimal.ZERO) < 0) {
            nuevoSaldo = BigDecimal.ZERO;
        }

        this.saldoPendiente =
                DecimalUtils.money(nuevoSaldo);
    }

    public BigDecimal obtenerTotalProgramadoDecimal() {
        return DecimalUtils.money(
                DecimalUtils.zeroIfNull(capitalProgramado)
                        .add(
                                DecimalUtils.zeroIfNull(
                                        interesProgramado
                                )
                        )
                        .add(
                                DecimalUtils.zeroIfNull(
                                        moraGenerada
                                )
                        )
        );
    }

    public double obtenerTotalProgramado() {
        return obtenerTotalProgramadoDecimal()
                .doubleValue();
    }

    /**
     * Saldo de mora considerando el pago acumulado.
     */
    public BigDecimal obtenerMoraPendienteDecimal() {
        BigDecimal mora =
                DecimalUtils.zeroIfNull(moraGenerada);

        BigDecimal aplicado =
                DecimalUtils.zeroIfNull(montoPagado)
                        .min(mora);

        return DecimalUtils.money(
                mora.subtract(aplicado)
                        .max(BigDecimal.ZERO)
        );
    }

    /**
     * Saldo de interés después de aplicar primero la mora.
     */
    public BigDecimal obtenerInteresPendienteDecimal() {
        BigDecimal mora =
                DecimalUtils.zeroIfNull(moraGenerada);

        BigDecimal interes =
                DecimalUtils.zeroIfNull(interesProgramado);

        BigDecimal pagoDisponible =
                DecimalUtils.zeroIfNull(montoPagado)
                        .subtract(mora)
                        .max(BigDecimal.ZERO);

        BigDecimal aplicado =
                pagoDisponible.min(interes);

        return DecimalUtils.money(
                interes.subtract(aplicado)
                        .max(BigDecimal.ZERO)
        );
    }

    /**
     * Saldo de capital después de aplicar mora e interés.
     */
    public BigDecimal obtenerCapitalPendienteDecimal() {
        BigDecimal mora =
                DecimalUtils.zeroIfNull(moraGenerada);

        BigDecimal interes =
                DecimalUtils.zeroIfNull(interesProgramado);

        BigDecimal capital =
                DecimalUtils.zeroIfNull(capitalProgramado);

        BigDecimal pagoDisponible =
                DecimalUtils.zeroIfNull(montoPagado)
                        .subtract(mora)
                        .subtract(interes)
                        .max(BigDecimal.ZERO);

        BigDecimal aplicado =
                pagoDisponible.min(capital);

        return DecimalUtils.money(
                capital.subtract(aplicado)
                        .max(BigDecimal.ZERO)
        );
    }

    public boolean tieneSaldoPendiente() {
        return saldoPendiente != null
                && saldoPendiente.compareTo(
                BigDecimal.ZERO
        ) > 0;
    }

    public boolean estaVencida() {
        return estaVencida(
                LocalDate.now(TimeConfig.ZONA_NEGOCIO)
        );
    }

    public boolean estaVencida(
            LocalDate fechaReferencia) {

        if (fechaReferencia == null) {
            throw new IllegalArgumentException(
                    "La fecha de referencia es obligatoria"
            );
        }

        return fechaVencimiento != null
                && fechaVencimiento.isBefore(
                fechaReferencia
        )
                && !estaPagada()
                && !estaReprogramada();
    }

    public boolean estaPagada() {
        return EstadoCuota.PAGADA.equals(
                this.estadoCuota
        );
    }

    public boolean estaPagoParcial() {
        return EstadoCuota.PAGO_PARCIAL.equals(
                this.estadoCuota
        );
    }

    public boolean estaReprogramada() {
        return EstadoCuota.REPROGRAMADA.equals(
                this.estadoCuota
        );
    }

    public void marcarReprogramada() {
        if (!estaPagada()) {
            this.estadoCuota =
                    EstadoCuota.REPROGRAMADA;
        }
    }

    public void marcarVencidaSiCorresponde() {
        marcarVencidaSiCorresponde(
                LocalDate.now(TimeConfig.ZONA_NEGOCIO)
        );
    }

    public void marcarVencidaSiCorresponde(
            LocalDate fechaReferencia) {

        if (estaVencida(fechaReferencia)
                && EstadoCuota.PENDIENTE.equals(
                this.estadoCuota
        )) {

            this.estadoCuota =
                    EstadoCuota.VENCIDA;
        }
    }

    private void validarComponentesProgramados() {
        if (capitalProgramado == null
                || capitalProgramado.compareTo(
                BigDecimal.ZERO
        ) < 0) {

            throw new IllegalArgumentException(
                    "El capital programado no es válido"
            );
        }

        if (interesProgramado == null
                || interesProgramado.compareTo(
                BigDecimal.ZERO
        ) < 0) {

            throw new IllegalArgumentException(
                    "El interés programado no es válido"
            );
        }
    }

    private void actualizarEstadoDespuesDePago() {
        if (!tieneSaldoPendiente()) {
            this.estadoCuota = EstadoCuota.PAGADA;
            return;
        }

        if (DecimalUtils.zeroIfNull(montoPagado)
                .compareTo(BigDecimal.ZERO) > 0) {

            this.estadoCuota =
                    EstadoCuota.PAGO_PARCIAL;
            return;
        }

        this.estadoCuota = EstadoCuota.PENDIENTE;
    }
}
