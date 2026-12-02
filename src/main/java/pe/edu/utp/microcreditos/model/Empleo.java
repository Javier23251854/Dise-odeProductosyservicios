package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;

@Entity
@Table(name = "empleo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Empleo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_empleo")
    private Long idEmpleo;

    @Column(name = "empresa", nullable = false, length = 120)
    private String empresa;

    @Column(name = "cargo", nullable = false, length = 80)
    private String cargo;

    @Column(name = "tipo_contrato", nullable = false, length = 50)
    private String tipoContrato;

    @Column(name = "antiguedad_meses", nullable = false)
    private Integer antiguedadMeses;

    @Column(name = "sueldo_mensual", nullable = false, precision = 15, scale = 2)
    private BigDecimal sueldoMensual;

    @ManyToOne
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    public void setSueldoMensual(BigDecimal sueldoMensual) {
        this.sueldoMensual = DecimalUtils.money(sueldoMensual);
    }

    public void setSueldoMensual(Double sueldoMensual) {
        this.sueldoMensual = DecimalUtils.money(sueldoMensual);
    }

    public void actualizarEmpleo(String empresa,
                                 String cargo,
                                 String tipoContrato,
                                 Integer antiguedadMeses,
                                 Double sueldoMensual) {
        actualizarEmpleo(
                empresa,
                cargo,
                tipoContrato,
                antiguedadMeses,
                DecimalUtils.money(sueldoMensual)
        );
    }

    public void actualizarEmpleo(String empresa,
                                 String cargo,
                                 String tipoContrato,
                                 Integer antiguedadMeses,
                                 BigDecimal sueldoMensual) {
        if (empresa == null || empresa.isBlank()) {
            throw new IllegalArgumentException("La empresa es obligatoria");
        }
        if (cargo == null || cargo.isBlank()) {
            throw new IllegalArgumentException("El cargo es obligatorio");
        }
        if (tipoContrato == null || tipoContrato.isBlank()) {
            throw new IllegalArgumentException("El tipo de contrato es obligatorio");
        }
        if (antiguedadMeses == null || antiguedadMeses < 0) {
            throw new IllegalArgumentException("La antigüedad en meses no es válida");
        }
        if (sueldoMensual == null || sueldoMensual.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El sueldo mensual debe ser mayor a cero");
        }

        this.empresa = empresa;
        this.cargo = cargo;
        this.tipoContrato = tipoContrato;
        this.antiguedadMeses = antiguedadMeses;
        this.sueldoMensual = DecimalUtils.money(sueldoMensual);
    }

    public boolean cumpleAntiguedadMinima(Integer mesesMinimos) {
        return mesesMinimos != null
                && antiguedadMeses != null
                && antiguedadMeses >= mesesMinimos;
    }

    /**
     * Valida que el empleo tenga datos suficientes y cumpla la
     * antigüedad exigida por la política crediticia.
     */
    public boolean esValidoParaEvaluacion(
            Integer mesesMinimos) {

        return empresa != null
                && !empresa.isBlank()
                && cargo != null
                && !cargo.isBlank()
                && tipoContrato != null
                && !tipoContrato.isBlank()
                && sueldoMensual != null
                && sueldoMensual.compareTo(
                BigDecimal.ZERO
        ) > 0
                && cumpleAntiguedadMinima(
                mesesMinimos
        );
    }
}
