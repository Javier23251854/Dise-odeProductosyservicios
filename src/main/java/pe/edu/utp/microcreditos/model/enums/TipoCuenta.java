package pe.edu.utp.microcreditos.model.enums;

public enum TipoCuenta {
    AHORROS {
        @Override
        public boolean permiteMedioDesembolso(String medio) {
            return "TRANSFERENCIA_BANCARIA".equalsIgnoreCase(medio)
                    || "DEPOSITO".equalsIgnoreCase(medio);
        }
    },
    CORRIENTE {
        @Override
        public boolean permiteMedioDesembolso(String medio) {
            return "TRANSFERENCIA_BANCARIA".equalsIgnoreCase(medio)
                    || "DEPOSITO".equalsIgnoreCase(medio);
        }
    },
    INTERBANCARIA {
        @Override
        public boolean permiteMedioDesembolso(String medio) {
            return "TRANSFERENCIA_INTERBANCARIA".equalsIgnoreCase(medio);
        }
    };

    public abstract boolean permiteMedioDesembolso(String medio);
}