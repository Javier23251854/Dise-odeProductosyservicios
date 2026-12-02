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
@Table(name = "ingreso")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Ingreso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ingreso")
    private Long idIngreso;

    @Column(name = "monto_mensual", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoMensual;

    @Column(name = "tipo_ingreso", nullable = false, length = 50)
    private String tipoIngreso;

    @Column(name = "fuente_ingreso", nullable = false, length = 100)
    private String fuenteIngreso;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDate fechaRegistro;

    @ManyToOne
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    public void setMontoMensual(BigDecimal montoMensual) {
        this.montoMensual = DecimalUtils.money(montoMensual);
    }

    public void setMontoMensual(Double montoMensual) {
        this.montoMensual = DecimalUtils.money(montoMensual);
    }

    public void registrar() {
        if (cliente == null) {
            throw new IllegalArgumentException("El ingreso debe estar asociado a un cliente");
        }
        if (montoMensual == null || montoMensual.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto mensual debe ser mayor a cero");
        }
        if (tipoIngreso == null || tipoIngreso.isBlank()) {
            throw new IllegalArgumentException("El tipo de ingreso es obligatorio");
        }
        if (fuenteIngreso == null || fuenteIngreso.isBlank()) {
            throw new IllegalArgumentException("La fuente de ingreso es obligatoria");
        }
        this.fechaRegistro = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
    }

    public void actualizarMonto(Double montoMensual) {
        actualizarMonto(DecimalUtils.money(montoMensual));
    }

    public void actualizarMonto(BigDecimal montoMensual) {
        if (montoMensual == null || montoMensual.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto mensual debe ser mayor a cero");
        }
        this.montoMensual = DecimalUtils.money(montoMensual);
    }

    /**
     * Determina si el ingreso puede utilizarse en una evaluación
     * crediticia.
     */
    public boolean esValidoParaEvaluacion() {
        return cliente != null
                && montoMensual != null
                && montoMensual.compareTo(
                BigDecimal.ZERO
        ) > 0
                && tipoIngreso != null
                && !tipoIngreso.isBlank()
                && fuenteIngreso != null
                && !fuenteIngreso.isBlank()
                && fechaRegistro != null;
    }

}
