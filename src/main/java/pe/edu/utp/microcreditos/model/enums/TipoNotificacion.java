package pe.edu.utp.microcreditos.model.enums;

/**
 * Tipos de notificación de cobranza disponibles.
 */
public enum TipoNotificacion {
    RECORDATORIO,
    AVISO_VENCIMIENTO,
    AVISO_MORA,

    /**
     * Alias histórico conservado por compatibilidad.
     * Internamente se normaliza a AVISO_MORA.
     */
    AVISOMORA,

    COBRANZA_PREJUDICIAL;

    public TipoNotificacion normalizar() {
        return this == AVISOMORA
                ? AVISO_MORA
                : this;
    }

    public boolean esCobranza() {
        TipoNotificacion tipo = normalizar();

        return tipo == AVISO_MORA
                || tipo == COBRANZA_PREJUDICIAL;
    }
}
