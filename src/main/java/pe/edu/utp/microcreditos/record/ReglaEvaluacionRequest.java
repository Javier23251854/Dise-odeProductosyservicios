package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReglaEvaluacionRequest {

    @NotBlank(message = "El nombre de la regla es obligatorio")
    @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
    private String nombreRegla;

    @NotBlank(message = "La descripción es obligatoria")
    @Size(max = 250, message = "La descripción no puede superar los 250 caracteres")
    private String descripcion;

    @NotNull(message = "El ingreso mínimo es obligatorio")
    @PositiveOrZero(message = "El ingreso mínimo no puede ser negativo")
    private Double ingresoMinimo;

    @NotNull(message = "El puntaje mínimo es obligatorio")
    @Min(value = 0, message = "El puntaje mínimo no puede ser menor que 0")
    @Max(value = 100, message = "El puntaje mínimo no puede ser mayor que 100")
    private Integer puntajeMinimo;

    @NotNull(message = "La deuda máxima permitida es obligatoria")
    @PositiveOrZero(message = "La deuda máxima permitida no puede ser negativa")
    private Double deudaMaximaPermitida;

    @NotNull(message = "La edad mínima es obligatoria")
    @Min(value = 18, message = "La edad mínima no puede ser menor que 18")
    @Max(value = 100, message = "La edad mínima no puede ser mayor que 100")
    private Integer edadMinima;

    @NotNull(message = "La edad máxima es obligatoria")
    @Min(value = 18, message = "La edad máxima no puede ser menor que 18")
    @Max(value = 100, message = "La edad máxima no puede ser mayor que 100")
    private Integer edadMaxima;

    @NotNull(message = "El estado de la regla es obligatorio")
    private EstadoRegla estadoRegla;

    @NotNull(message = "El ID del tipo de crédito es obligatorio")
    @Positive(message = "El ID del tipo de crédito debe ser positivo")
    private Long idTipoCredito;
}
