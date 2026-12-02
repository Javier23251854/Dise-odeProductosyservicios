package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReprogramacionResponse {

    private Long idReprogramacion;
    private Long idCredito;
    private String numeroCredito;
    private LocalDate fechaSolicitud;
    private String motivo;
    private Integer nuevoPlazoMeses;
    private Double saldoCapital;
    private Double montoMoraReprogramada;
    private Double montoTotalReprogramado;
    private Double nuevaCuotaReferencial;
    private String estadoReprogramacion;
    private boolean pendiente;
    private boolean aprobada;
    private boolean rechazada;
    private boolean procesada;
}
