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
@Table(name = "desembolso")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Desembolso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_desembolso")
    private Long idDesembolso;

    @Column(name = "fecha_desembolso", nullable = false)
    private LocalDate fechaDesembolso;

    @Column(name = "monto_desembolsado", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoDesembolsado;

    @Column(name = "medio_desembolso", nullable = false, length = 40)
    private String medioDesembolso;

    @Column(name = "numero_operacion", nullable = false, unique = true, length = 40)
    private String numeroOperacion;

    @Column(name = "estado_desembolso", nullable = false, length = 30)
    private String estadoDesembolso;

    @ManyToOne
    @JoinColumn(name = "id_credito", nullable = false)
    private Credito credito;

    @ManyToOne
    @JoinColumn(name = "id_cuenta", nullable = false)
    private CuentaBancaria cuentaBancaria;

    public void setMontoDesembolsado(BigDecimal montoDesembolsado) {
        this.montoDesembolsado = DecimalUtils.money(montoDesembolsado);
    }

    public void setMontoDesembolsado(Double montoDesembolsado) {
        this.montoDesembolsado = DecimalUtils.money(montoDesembolsado);
    }

    public void registrar() {
        if (credito == null) {
            throw new IllegalArgumentException("El desembolso debe estar asociado a un crédito");
        }
        if (cuentaBancaria == null || !cuentaBancaria.validarCuenta()) {
            throw new IllegalArgumentException("La cuenta bancaria no es válida para el desembolso");
        }
        if (montoDesembolsado == null || montoDesembolsado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto desembolsado debe ser mayor a cero");
        }
        if (medioDesembolso == null || medioDesembolso.isBlank()) {
            throw new IllegalArgumentException("El medio de desembolso es obligatorio");
        }
        if (!cuentaBancaria.permiteDesembolsoPor(medioDesembolso)) {
            throw new IllegalArgumentException("La cuenta bancaria no permite el medio de desembolso indicado");
        }
        if (numeroOperacion == null || numeroOperacion.isBlank()) {
            throw new IllegalArgumentException("El número de operación es obligatorio");
        }

        this.fechaDesembolso = LocalDate.now(TimeConfig.ZONA_NEGOCIO);
        this.estadoDesembolso = "CONFIRMADO";
        credito.desembolsar();
    }

    public boolean estaConfirmado() {
        return estadoDesembolso != null && estadoDesembolso.equalsIgnoreCase("CONFIRMADO");
    }
}
