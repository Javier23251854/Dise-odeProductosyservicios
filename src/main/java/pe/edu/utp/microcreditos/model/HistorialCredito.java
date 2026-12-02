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
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.model.enums.CalificacionHistorial;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "historial_credito")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class HistorialCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial")
    private Long idHistorial;

    @Column(
            name = "entidad_consultada",
            nullable = false,
            length = 100
    )
    private String entidadConsultada;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "calificacion",
            nullable = false,
            length = 30
    )
    private CalificacionHistorial calificacion;

    @Column(
            name = "deuda_vigente",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal deudaVigente;

    @Column(
            name = "deuda_atrasada",
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal deudaAtrasada;

    @Column(name = "fecha_consulta", nullable = false)
    private LocalDate fechaConsulta;

    @ManyToOne
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    public void setDeudaVigente(
            BigDecimal deudaVigente) {

        this.deudaVigente =
                DecimalUtils.money(deudaVigente);
    }

    public void setDeudaVigente(Double deudaVigente) {
        this.deudaVigente =
                DecimalUtils.money(deudaVigente);
    }

    public void setDeudaAtrasada(
            BigDecimal deudaAtrasada) {

        this.deudaAtrasada =
                DecimalUtils.money(deudaAtrasada);
    }

    public void setDeudaAtrasada(Double deudaAtrasada) {
        this.deudaAtrasada =
                DecimalUtils.money(deudaAtrasada);
    }

    /**
     * Registra una consulta externa que luego será utilizada durante
     * la evaluación crediticia del cliente.
     */
    public void registrarConsulta(
            Cliente cliente,
            String entidadConsultada,
            CalificacionHistorial calificacion,
            BigDecimal deudaVigente,
            BigDecimal deudaAtrasada) {

        if (cliente == null) {
            throw new IllegalArgumentException(
                    "El cliente es obligatorio"
            );
        }

        if (entidadConsultada == null
                || entidadConsultada.isBlank()
                || entidadConsultada.trim().length() > 100) {

            throw new IllegalArgumentException(
                    "La entidad consultada es obligatoria "
                            + "y no puede superar 100 caracteres"
            );
        }

        if (calificacion == null) {
            throw new IllegalArgumentException(
                    "La calificación crediticia "
                            + "es obligatoria"
            );
        }

        validarDeuda(
                deudaVigente,
                "La deuda vigente"
        );

        validarDeuda(
                deudaAtrasada,
                "La deuda atrasada"
        );

        this.cliente = cliente;
        this.entidadConsultada =
                entidadConsultada.trim();
        this.calificacion = calificacion;
        this.deudaVigente =
                DecimalUtils.money(deudaVigente);
        this.deudaAtrasada =
                DecimalUtils.money(deudaAtrasada);
        this.fechaConsulta =
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                );
    }

    public BigDecimal calcularDeudaTotal() {
        BigDecimal vigente =
                DecimalUtils.zeroIfNull(
                        deudaVigente
                );

        BigDecimal atrasada =
                DecimalUtils.zeroIfNull(
                        deudaAtrasada
                );

        return DecimalUtils.money(
                vigente.add(atrasada)
        );
    }

    public boolean tieneAtraso() {
        return DecimalUtils.isPositive(
                deudaAtrasada
        );
    }

    public boolean esRiesgoAlto() {
        return CalificacionHistorial
                .DEFICIENTE.equals(calificacion)
                || CalificacionHistorial
                .DUDOSO.equals(calificacion)
                || CalificacionHistorial
                .PERDIDA.equals(calificacion);
    }

    public boolean consultaReciente(
            int mesesMaximos) {

        return consultaReciente(
                mesesMaximos,
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                )
        );
    }

    public boolean consultaReciente(
            int mesesMaximos,
            LocalDate fechaReferencia) {

        if (mesesMaximos <= 0
                || fechaReferencia == null
                || fechaConsulta == null) {

            return false;
        }

        LocalDate limite =
                fechaReferencia.minusMonths(
                        mesesMaximos
                );

        return !fechaConsulta.isBefore(limite)
                && !fechaConsulta.isAfter(
                fechaReferencia
        );
    }

    public boolean esAptoParaEvaluacion() {
        return consultaReciente(6)
                && !esRiesgoAlto();
    }

    private void validarDeuda(
            BigDecimal deuda,
            String nombre) {

        if (deuda == null
                || deuda.compareTo(
                BigDecimal.ZERO
        ) < 0) {

            throw new IllegalArgumentException(
                    nombre
                            + " no puede ser nula "
                            + "ni negativa"
            );
        }
    }
}
