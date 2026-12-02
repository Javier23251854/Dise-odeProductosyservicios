package pe.edu.utp.microcreditos.credistock.identity;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

/** P3-B1: validate declared data before persistence; not identity verification. */
final class OnboardingInputValidation {
    private static final Pattern EMAIL = Pattern.compile(
        "[a-z0-9!#$%&\'*+/=?^_{|}~-]+(?:\\.[a-z0-9!#$%&\'*+/=?^_{|}~-]+)*@"
        + "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+");
    private OnboardingInputValidation() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new SecurityFault(400, message);
    }

    static String requiredText(String value, int max, String label) {
        check(value != null && !value.isBlank(), label + " es obligatorio");
        check(value.length() <= max && value.codePoints().noneMatch(Character::isISOControl),
            label + " no tiene un formato o longitud válidos");
        return value.strip();
    }

    static String email(String raw) {
        // username is VARCHAR(80), narrower than the temporary session email.
        String value = requiredText(raw, 80, "El correo").toLowerCase(Locale.ROOT);
        check(value.length() <= 80 && EMAIL.matcher(value).matches()
            && value.indexOf('@') <= 64, "El correo no tiene un formato válido");
        return value;
    }

    static String commerceName(String value) {
        // display_name VARCHAR(100) is the narrowest final column.
        return requiredText(value, 100, "El nombre comercial");
    }

    static void credentials(String id, String secret) {
        check(id != null && !id.isBlank() && id.length() <= 100
            && secret != null && !secret.isBlank() && secret.length() <= 200,
            "Credenciales de registro no válidas");
    }

    static void otp(OnboardingRequests.VerifyOtp q) {
        credentials(q.sessionId(), q.secretKey());
        check(q.code() != null && q.code().matches("[0-9]{6}"), "El código debe contener 6 dígitos");
    }

    static void personal(OnboardingRequests.SubmitData q, LocalDate today) {
        credentials(q.sessionId(), q.secretKey());
        check(q.dni() != null && q.dni().matches("[0-9]{8}"), "El DNI debe contener 8 dígitos");
        requiredText(q.name(), 200, "El nombre");
        requiredText(q.address(), 300, "La dirección");
        check(q.dob() != null && q.dob().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"),
            "La fecha de nacimiento no tiene un formato válido");
        LocalDate dob;
        try {
            dob = LocalDate.parse(q.dob());
        } catch (DateTimeParseException e) {
            throw new SecurityFault(400, "La fecha de nacimiento no tiene un formato válido");
        }
        check(dob.getYear() > 0 && !dob.isAfter(today.minusYears(18)),
            "El titular debe tener al menos 18 años");
    }

    static void personal(OnboardingRequests.SubmitData q) {
        personal(q, LocalDate.now(ZoneId.of("America/Lima")));
    }

    static void finalFields(OnboardingRequests.Finalize q) {
        credentials(q.sessionId(), q.secretKey());
        check(q.password() != null && !q.password().isBlank()
            && q.password().length() >= 12 && q.password().length() <= 128,
            "La contraseña debe tener entre 12 y 128 caracteres");
        if (q.ruc() != null)
            check(q.ruc().matches("[0-9]{11}"), "El RUC debe contener 11 dígitos");
        if (q.activity() != null) requiredText(q.activity(), 80, "La actividad");
        check(q.businessAgeMonths() == null || q.businessAgeMonths() <= 1200,
            "La antigüedad del negocio no puede superar 1200 meses");
    }

    static void rucForDni(String ruc, String dni) {
        if (ruc != null && ruc.startsWith("10"))
            check(dni != null && ruc.substring(2, 10).equals(dni),
                "El RUC de persona natural no coincide con el DNI declarado");
    }
}
