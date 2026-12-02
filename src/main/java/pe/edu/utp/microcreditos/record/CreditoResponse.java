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
public class CreditoResponse {

    private Long idCredito;
    private String numeroCredito;
    private LocalDate fechaAprobacion;
    private Double montoAprobado;
    private Integer plazoMeses;
    private String estadoCredito;
    private Double saldoCapital;
}