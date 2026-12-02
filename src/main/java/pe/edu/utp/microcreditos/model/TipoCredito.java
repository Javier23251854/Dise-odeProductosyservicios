package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "tipo_credito")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TipoCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tipo_credito")
    private Long idTipoCredito;

    @Column(name = "nombre", nullable = false, unique = true, length = 80)
    private String nombre;

    @Column(name = "descripcion", length = 200)
    private String descripcion;

    @Column(name = "monto_minimo", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoMinimo;

    @Column(name = "monto_maximo", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoMaximo;

    @Column(name = "tasa_interes_base", nullable = false)
    private Double tasaInteresBase;

    @Column(name = "plazo_minimo_meses", nullable = false)
    private Integer plazoMinimoMeses;

    @Column(name = "plazo_maximo_meses", nullable = false)
    private Integer plazoMaximoMeses;

    @OneToMany(mappedBy = "tipoCredito")
    private List<ReglaEvaluacion> reglasEvaluacion = new ArrayList<>();

    public void setMontoMinimo(BigDecimal montoMinimo) {
        this.montoMinimo = DecimalUtils.money(montoMinimo);
    }

    public void setMontoMinimo(Double montoMinimo) {
        this.montoMinimo = DecimalUtils.money(montoMinimo);
    }

    public void setMontoMaximo(BigDecimal montoMaximo) {
        this.montoMaximo = DecimalUtils.money(montoMaximo);
    }

    public void setMontoMaximo(Double montoMaximo) {
        this.montoMaximo = DecimalUtils.money(montoMaximo);
    }

    public boolean permiteMonto(Double monto) {
        return permiteMonto(DecimalUtils.money(monto));
    }

    public boolean permiteMonto(BigDecimal monto) {
        return monto != null
                && montoMinimo != null
                && montoMaximo != null
                && monto.compareTo(montoMinimo) >= 0
                && monto.compareTo(montoMaximo) <= 0;
    }

    public boolean permitePlazo(Integer plazoMeses) {
        return plazoMeses != null
                && plazoMinimoMeses != null
                && plazoMaximoMeses != null
                && plazoMeses >= plazoMinimoMeses
                && plazoMeses <= plazoMaximoMeses;
    }

    public void validarConfiguracion() {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del tipo de crédito es obligatorio");
        }
        if (montoMinimo == null || montoMinimo.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto mínimo debe ser mayor a cero");
        }
        if (montoMaximo == null || montoMaximo.compareTo(montoMinimo) < 0) {
            throw new IllegalArgumentException("El monto máximo debe ser mayor o igual al monto mínimo");
        }
        if (tasaInteresBase == null || tasaInteresBase < 0) {
            throw new IllegalArgumentException("La tasa de interés base no es válida");
        }
        if (plazoMinimoMeses == null || plazoMinimoMeses <= 0) {
            throw new IllegalArgumentException("El plazo mínimo debe ser mayor a cero");
        }
        if (plazoMaximoMeses == null || plazoMaximoMeses < plazoMinimoMeses) {
            throw new IllegalArgumentException("El plazo máximo debe ser mayor o igual al plazo mínimo");
        }
    }
}
