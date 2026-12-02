package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PerfilCrediticioResponse {

    private Long idCliente;
    private String codigoCliente;
    private String nombreCliente;

    private boolean clienteActivo;
    private boolean mayorDeEdad;

    private boolean dniRegistrado;
    private boolean dniValido;
    private boolean dniVigente;
    private boolean dniAptoParaEvaluacion;

    private Integer direccionesValidas;
    private Integer empleosValidos;
    private Integer ingresosValidos;
    private Integer referenciasValidas;

    private Double ingresoTotalMensual;

    private boolean historialRegistrado;
    private boolean historialReciente;
    private boolean historialRiesgoAlto;

    private Integer porcentajeCompletitud;
    private boolean aptoParaEvaluacion;

    private List<String> observaciones =
            new ArrayList<>();
}
