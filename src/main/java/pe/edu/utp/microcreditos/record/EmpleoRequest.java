package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EmpleoRequest {

    @NotBlank(message = "La empresa es obligatoria")
    @Size(max = 150, message = "La empresa no puede superar los 150 caracteres")
    private String empresa;

    @NotBlank(message = "El cargo es obligatorio")
    @Size(max = 100, message = "El cargo no puede superar los 100 caracteres")
    private String cargo;

    @NotBlank(message = "El tipo de contrato es obligatorio")
    @Size(max = 50, message = "El tipo de contrato no puede superar los 50 caracteres")
    private String tipoContrato;

    @NotNull(message = "La antigüedad laboral es obligatoria")
    @PositiveOrZero(message = "La antigüedad laboral no puede ser negativa")
    private Integer antiguedadMeses;

    @NotNull(message = "El sueldo mensual es obligatorio")
    @Positive(message = "El sueldo mensual debe ser mayor a cero")
    private Double sueldoMensual;
}
