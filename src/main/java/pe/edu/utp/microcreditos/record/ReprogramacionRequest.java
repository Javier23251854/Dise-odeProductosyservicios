package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReprogramacionRequest {

    @NotNull(message = "El ID del crédito es obligatorio")
    @Positive(message = "El ID del crédito debe ser positivo")
    private Long idCredito;

    @NotBlank(message = "El motivo de la reprogramación es obligatorio")
    @Size(max = 250, message = "El motivo no puede superar los 250 caracteres")
    private String motivo;

    @NotNull(message = "El nuevo plazo es obligatorio")
    @Min(value = 1, message = "El nuevo plazo debe ser de al menos 1 mes")
    @Max(value = 120, message = "El nuevo plazo no puede superar los 120 meses")
    private Integer nuevoPlazoMeses;
}
