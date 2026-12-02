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
public class ContratoCreditoResponse {

    private Long idContrato;
    private String numeroContrato;
    private LocalDate fechaContrato;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private String condiciones;
    private boolean vigente;
    private Long idCredito;
    private String numeroCredito;
    private String estadoCredito;
}