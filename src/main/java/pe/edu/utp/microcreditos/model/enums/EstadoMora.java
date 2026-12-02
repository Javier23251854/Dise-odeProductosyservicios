package pe.edu.utp.microcreditos.model.enums;

public enum EstadoMora {
    GENERADA,
    PAGADA,
    CONDONADA,

    /**
     * La mora fue incorporada al nuevo cronograma de una
     * reprogramación y ya no debe cobrarse por separado.
     */
    REPROGRAMADA
}

