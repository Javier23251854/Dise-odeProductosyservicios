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
public class CronogramaResponse {

    private Long idCronograma;
    private Integer numeroCuotas;
    private LocalDate fechaPrimerVencimiento;
    private Double montoTotalProgramado;
    private String estadoCronograma;
    private boolean vigente;
    private boolean reprogramado;
    private boolean finalizado;
    private boolean actual;
}
