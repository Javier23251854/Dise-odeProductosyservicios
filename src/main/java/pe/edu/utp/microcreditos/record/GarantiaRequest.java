package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.TipoGarantia;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GarantiaRequest {

    @NotNull(message = "El ID del crédito es obligatorio")
    @Positive(message = "El ID del crédito debe ser positivo")
    private Long idCredito;

    @NotNull(message = "El tipo de garantía es obligatorio")
    private TipoGarantia tipoGarantia;

    @NotBlank(message = "La descripción de la garantía es obligatoria")
    @Size(max = 250, message = "La descripción no puede superar los 250 caracteres")
    private String descripcion;

    @NotNull(message = "El valor comercial es obligatorio")
    @Positive(message = "El valor comercial debe ser mayor a cero")
    private Double valorComercial;
}
