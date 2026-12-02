package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AnalistaResponse {

    private Long idAnalista;
    private String codigoEmpleado;
    private String nombresCompletos;
    private String correo;
    private String estadoAnalista;
    private boolean activo;
}
