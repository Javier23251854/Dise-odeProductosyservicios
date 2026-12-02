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
@Table(name = "pago")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Long idPago;

    @Column(name = "fecha_pago", nullable = false)
    private LocalDate fechaPago;

    @Column(name = "monto_pagado", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoPagado;

    @Column(name = "medio_pago", nullable = false, length = 40)
    private String medioPago;

    @Column(name = "numero_operacion", nullable = false, unique = true, length = 40)
    private String numeroOperacion;

    @Column(name = "observacion", length = 200)
    private String observacion;

    @Column(
            name = "monto_aplicado_mora",
            precision = 15,
            scale = 2
    )
    private BigDecimal montoAplicadoMora;

    @Column(
            name = "monto_aplicado_interes",
            precision = 15,
            scale = 2
    )
    private BigDecimal montoAplicadoInteres;

    @Column(
            name = "monto_aplicado_capital",
            precision = 15,
            scale = 2
    )
    private BigDecimal montoAplicadoCapital;

    @ManyToOne
    @JoinColumn(name = "id_cuota", nullable = false)
    private Cuota cuota;

    public void setMontoPagado(BigDecimal montoPagado) {
        this.montoPagado = DecimalUtils.money(montoPagado);
    }

    public void setMontoPagado(Double montoPagado) {
        this.montoPagado = DecimalUtils.money(montoPagado);
    }

    public void setMontoAplicadoMora(
            BigDecimal montoAplicadoMora) {

        this.montoAplicadoMora =
                DecimalUtils.money(
                        montoAplicadoMora
                );
    }

    public void setMontoAplicadoInteres(
            BigDecimal montoAplicadoInteres) {

        this.montoAplicadoInteres =
                DecimalUtils.money(
                        montoAplicadoInteres
                );
    }

    public void setMontoAplicadoCapital(
            BigDecimal montoAplicadoCapital) {

        this.montoAplicadoCapital =
                DecimalUtils.money(
                        montoAplicadoCapital
                );
    }

    public void registrarDistribucion(
            BigDecimal aplicadoMora,
            BigDecimal aplicadoInteres,
            BigDecimal aplicadoCapital) {

        validarComponenteDistribucion(
                aplicadoMora,
                "mora"
        );
        validarComponenteDistribucion(
                aplicadoInteres,
                "interés"
        );
        validarComponenteDistribucion(
                aplicadoCapital,
                "capital"
        );

        BigDecimal mora =
                DecimalUtils.money(aplicadoMora);

        BigDecimal interes =
                DecimalUtils.money(aplicadoInteres);

        BigDecimal capital =
                DecimalUtils.money(aplicadoCapital);

        BigDecimal totalDistribuido =
                DecimalUtils.money(
                        mora.add(interes)
                                .add(capital)
                );

        if (montoPagado == null
                || totalDistribuido.compareTo(
                montoPagado
        ) != 0) {

            throw new IllegalArgumentException(
                    "La distribución del pago debe coincidir "
                            + "con el monto recibido"
            );
        }

        this.montoAplicadoMora = mora;
        this.montoAplicadoInteres = interes;
        this.montoAplicadoCapital = capital;
    }

    public void aplicarPago() {
        if (cuota == null) {
            throw new IllegalArgumentException("El pago debe estar asociado a una cuota");
        }
        if (montoPagado == null || montoPagado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto pagado debe ser mayor a cero");
        }
        if (medioPago == null || medioPago.isBlank()) {
            throw new IllegalArgumentException("El medio de pago es obligatorio");
        }
        if (numeroOperacion == null || numeroOperacion.isBlank()) {
            throw new IllegalArgumentException("El número de operación es obligatorio");
        }
        if (fechaPago == null) {
            fechaPago = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
        }

        cuota.registrarPago(montoPagado);
    }

    private void validarComponenteDistribucion(
            BigDecimal valor,
            String componente) {

        if (valor == null
                || DecimalUtils.isNegative(valor)) {

            throw new IllegalArgumentException(
                    "El monto aplicado a "
                            + componente
                            + " no puede ser nulo ni negativo"
            );
        }
    }
}
