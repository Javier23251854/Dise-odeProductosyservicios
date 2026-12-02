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
public class SolicitudCreditoResponse {

    private Long idSolicitud;
    private LocalDate fechaSolicitud;
    private Double montoSolicitado;
    private Integer plazoMeses;
    private String motivo;
    private String estadoSolicitud;
    private String nombreCliente;
    private String tipoCredito;
    private String sede;
}