package pe.edu.utp.microcreditos.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoGarantia;
import pe.edu.utp.microcreditos.model.enums.TipoGarantia;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;

@Entity
@Table(name = "garantia")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Garantia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_garantia")
    private Long idGarantia;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_garantia", nullable = false, length = 30)
    private TipoGarantia tipoGarantia;

    @Column(name = "descripcion", nullable = false, length = 250)
    private String descripcion;

    @Column(name = "valor_comercial", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorComercial;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_garantia", nullable = false, length = 30)
    private EstadoGarantia estadoGarantia;

    @ManyToOne
    @JoinColumn(name = "id_credito", nullable = false)
    private Credito credito;

    public void setValorComercial(BigDecimal valorComercial) {
        this.valorComercial = DecimalUtils.money(valorComercial);
    }

    public void setValorComercial(Double valorComercial) {
        this.valorComercial = DecimalUtils.money(valorComercial);
    }

    public void actualizarValor(Double valorComercial) {
        actualizarValor(DecimalUtils.money(valorComercial));
    }

    public void actualizarValor(BigDecimal valorComercial) {
        if (valorComercial == null || valorComercial.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El valor comercial debe ser mayor a cero");
        }
        this.valorComercial = DecimalUtils.money(valorComercial);
    }

    public boolean estaActiva() {
        return EstadoGarantia.ACTIVA.equals(this.estadoGarantia);
    }
}
