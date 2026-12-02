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
public class HistorialCreditoResponse {

    private Long idHistorial;
    private Long idCliente;
    private String codigoCliente;
    private String nombreCliente;
    private String entidadConsultada;
    private String calificacion;
    private Double deudaVigente;
    private Double deudaAtrasada;
    private Double deudaTotal;
    private LocalDate fechaConsulta;
    private boolean tieneAtraso;
    private boolean riesgoAlto;
    private boolean consultaReciente;
    private boolean aptoParaEvaluacion;
}

