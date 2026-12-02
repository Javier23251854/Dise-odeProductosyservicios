package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ClienteResponse {

    private Long idCliente;
    private String codigoCliente;
    private String nombresCompletos;
    private String telefono;
    private String correo;
    private String numeroDni;
    private String estadoCliente;
}