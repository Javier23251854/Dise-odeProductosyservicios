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
public class CuotaResponse {

    private Long idCuota;
    private Integer numeroCuota;
    private LocalDate fechaVencimiento;
    private Double saldoPendiente;
    private Double totalProgramado;
    private String estadoCuota;
}
