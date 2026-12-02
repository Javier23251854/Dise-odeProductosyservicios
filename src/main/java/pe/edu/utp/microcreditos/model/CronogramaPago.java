package pe.edu.utp.microcreditos.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Cronograma de pagos asociado a un crédito.
 * Un crédito puede conservar varios cronogramas históricos.
 */
@Entity
@Table(name = "cronograma_pago")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CronogramaPago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cronograma")
    private Long idCronograma;

    @Version
    @Column(name = "version_registro", nullable = false)
    private Long version;

    @Column(name = "fecha_generacion", nullable = false)
    private LocalDate fechaGeneracion;

    @Column(name = "numero_cuotas", nullable = false)
    private Integer numeroCuotas;

    @Column(
            name = "fecha_primer_vencimiento",
            nullable = false
    )
    private LocalDate fechaPrimerVencimiento;

    @Column(
            name = "monto_total_programado",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal montoTotalProgramado;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "estado_cronograma",
            nullable = false,
            length = 30
    )
    private EstadoCronograma estadoCronograma;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_credito", nullable = false)
    private Credito credito;

    @OneToMany(
            mappedBy = "cronogramaPago",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<Cuota> cuotas =
            new ArrayList<>();

    public void setMontoTotalProgramado(
            BigDecimal montoTotalProgramado) {

        this.montoTotalProgramado =
                DecimalUtils.money(
                        montoTotalProgramado
                );
    }

    public void setMontoTotalProgramado(
            Double montoTotalProgramado) {

        this.montoTotalProgramado =
                DecimalUtils.money(
                        montoTotalProgramado
                );
    }

    public void generar(
            Integer numeroCuotas,
            LocalDate fechaPrimerVencimiento,
            Double montoTotalProgramado) {

        generar(
                numeroCuotas,
                fechaPrimerVencimiento,
                DecimalUtils.money(
                        montoTotalProgramado
                )
        );
    }

    public void generar(
            Integer numeroCuotas,
            LocalDate fechaPrimerVencimiento,
            BigDecimal montoTotalProgramado) {

        if (numeroCuotas == null
                || numeroCuotas <= 0) {

            throw new IllegalArgumentException(
                    "El número de cuotas debe "
                            + "ser mayor a cero"
            );
        }

        if (fechaPrimerVencimiento == null
                || !fechaPrimerVencimiento.isAfter(
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                )
        )) {

            throw new IllegalArgumentException(
                    "La fecha del primer vencimiento "
                            + "debe ser futura"
            );
        }

        if (montoTotalProgramado == null
                || montoTotalProgramado.compareTo(
                BigDecimal.ZERO
        ) <= 0) {

            throw new IllegalArgumentException(
                    "El monto total programado "
                            + "debe ser mayor a cero"
            );
        }

        this.numeroCuotas = numeroCuotas;
        this.fechaPrimerVencimiento =
                fechaPrimerVencimiento;
        this.montoTotalProgramado =
                DecimalUtils.money(
                        montoTotalProgramado
                );
        this.fechaGeneracion =
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                );
        this.estadoCronograma =
                EstadoCronograma.GENERADO;
    }

    public void agregarCuota(Cuota cuota) {
        if (cuota == null) {
            throw new IllegalArgumentException(
                    "La cuota es obligatoria"
            );
        }

        if (this.cuotas == null) {
            this.cuotas = new ArrayList<>();
        }

        this.cuotas.add(cuota);
        cuota.setCronogramaPago(this);
    }

    public void marcarReprogramado() {
        if (estaFinalizado()) {
            throw new IllegalStateException(
                    "Un cronograma finalizado "
                            + "no puede reprogramarse"
            );
        }

        this.estadoCronograma =
                EstadoCronograma.REPROGRAMADO;
    }

    /**
     * Marca el cronograma como FINALIZADO cuando todas sus cuotas
     * están pagadas.
     *
     * @return true cuando la transición fue realizada.
     */
    public boolean finalizarSiCorresponde() {
        if (!todasLasCuotasPagadas()) {
            return false;
        }

        this.estadoCronograma =
                EstadoCronograma.FINALIZADO;

        return true;
    }

    public boolean todasLasCuotasPagadas() {
        return cuotas != null
                && !cuotas.isEmpty()
                && cuotas.stream()
                .allMatch(Cuota::estaPagada);
    }

    public boolean estaVigente() {
        return EstadoCronograma.GENERADO.equals(
                this.estadoCronograma
        );
    }

    public boolean estaReprogramado() {
        return EstadoCronograma.REPROGRAMADO.equals(
                this.estadoCronograma
        );
    }

    public boolean estaFinalizado() {
        return EstadoCronograma.FINALIZADO.equals(
                this.estadoCronograma
        );
    }
}
