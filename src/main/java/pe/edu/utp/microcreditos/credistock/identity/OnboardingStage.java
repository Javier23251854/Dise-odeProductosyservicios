package pe.edu.utp.microcreditos.credistock.identity;

import pe.edu.utp.microcreditos.credistock.SecurityFault;

/** The persisted onboarding vocabulary; consumption is a separate terminal marker. */
enum OnboardingStage {
    PENDING_OTP,
    OTP_VERIFIED,
    BIOMETRICS_REQUIRED,
    BIOMETRICS_VERIFIED;

    static OnboardingStage read(Object value) {
        if (value instanceof String name) {
            for (var stage : values()) {
                if (stage.name().equals(name)) return stage;
            }
        }
        throw new SecurityFault(409, "Estado inválido de sesión");
    }

    OnboardingStage next() {
        return switch (this) {
            case PENDING_OTP -> OTP_VERIFIED;
            case OTP_VERIFIED -> BIOMETRICS_REQUIRED;
            case BIOMETRICS_REQUIRED -> BIOMETRICS_VERIFIED;
            case BIOMETRICS_VERIFIED -> throw new SecurityFault(409, "No hay transición posterior de biometría");
        };
    }
}
