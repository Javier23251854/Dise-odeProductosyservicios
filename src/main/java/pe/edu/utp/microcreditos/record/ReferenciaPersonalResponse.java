package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReferenciaPersonalResponse {
    private Long idReferencia;
    private String nombres;
    private String apellidos;
    private String parentesco;
    private String telefono;
    private String nombreCliente;
}