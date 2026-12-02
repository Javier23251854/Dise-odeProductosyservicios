package pe.edu.utp.microcreditos.record;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class MoraResponse {

    private Long idMora;
    private Double montoMora;
    private Integer diasAtraso;
    private LocalDate fechaCalculo;
    private String estadoMora;
    private Long idCuota;
    private Integer numeroCuota;
    private Double saldoPendienteCuota;
    private String estadoCuota;
}
