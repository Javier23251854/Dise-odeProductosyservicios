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
public class IngresoResponse {
    private Long idIngreso;
    private Double montoMensual;
    private String tipoIngreso;
    private String fuenteIngreso;
    private LocalDate fechaRegistro;
    private String nombreCliente;
}