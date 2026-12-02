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
public class DniResponse {

    private Long idDni;
    private String numeroDni;
    private LocalDate fechaEmision;
    private LocalDate fechaCaducidad;
    private boolean vigente;
    private Long idCliente;
    private String nombreCliente;
}