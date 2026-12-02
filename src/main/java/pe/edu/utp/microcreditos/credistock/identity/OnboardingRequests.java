package pe.edu.utp.microcreditos.credistock.identity;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public interface OnboardingRequests {
    record Start(
        @NotBlank String email, 
        @NotBlank String commerceName,
        String entityId) {
        public Start(String email, String commerceName) { this(email, commerceName, null); }
    }
        
    record VerifyOtp(
        @NotBlank String sessionId, 
        @NotBlank String secretKey, 
        @NotBlank String code) {}
        
    record SubmitData(
        @NotBlank String sessionId, 
        @NotBlank String secretKey, 
        @NotBlank String dni, 
        @NotBlank String name, 
        String dob, 
        String address, 
        String faceImageBase64, 
        String dniImageBase64) {}
        
    record Finalize(
        @NotBlank String sessionId, 
        @NotBlank String secretKey, 
        @NotBlank String password,
        String ruc,
        String activity,
        @PositiveOrZero(message = "Las ventas mensuales no pueden ser negativas")
        @Digits(integer = 15, fraction = 4, message = "Las ventas mensuales exceden la precisión permitida")
        BigDecimal monthlySales,
        @PositiveOrZero(message = "La antigüedad del negocio no puede ser negativa")
        Integer businessAgeMonths,
        @PositiveOrZero(message = "Los gastos operativos no pueden ser negativos")
        @Digits(integer = 15, fraction = 4, message = "Los gastos operativos exceden la precisión permitida")
        BigDecimal operatingExpenses,
        @PositiveOrZero(message = "La deuda externa no puede ser negativa")
        @Digits(integer = 15, fraction = 4, message = "La deuda externa excede la precisión permitida")
        BigDecimal externalDebt,
        Boolean bureauConsent) {}
}

