package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.DecimalMax;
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

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TipoCreditoRequest {

    @NotBlank(message = "El nombre del tipo de crédito es obligatorio")
    @Size(max = 80, message = "El nombre no puede superar los 80 caracteres")
    private String nombre;

    @Size(max = 200, message = "La descripción no puede superar los 200 caracteres")
    private String descripcion;

    @NotNull(message = "El monto mínimo es obligatorio")
    @Positive(message = "El monto mínimo debe ser mayor a cero")
    private Double montoMinimo;

    @NotNull(message = "El monto máximo es obligatorio")
    @Positive(message = "El monto máximo debe ser mayor a cero")
    private Double montoMaximo;

    @NotNull(message = "La tasa de interés base es obligatoria")
    @PositiveOrZero(message = "La tasa de interés base no puede ser negativa")
    @DecimalMax(value = "100.0", message = "La tasa de interés base no puede superar el 100%")
    private Double tasaInteresBase;

    @NotNull(message = "El plazo mínimo es obligatorio")
    @Min(value = 1, message = "El plazo mínimo debe ser de al menos 1 mes")
    @Max(value = 120, message = "El plazo mínimo no puede superar los 120 meses")
    private Integer plazoMinimoMeses;

    @NotNull(message = "El plazo máximo es obligatorio")
    @Min(value = 1, message = "El plazo máximo debe ser de al menos 1 mes")
    @Max(value = 120, message = "El plazo máximo no puede superar los 120 meses")
    private Integer plazoMaximoMeses;
}
