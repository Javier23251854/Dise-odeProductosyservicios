package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.model.CorrelativoCredito;
import pe.edu.utp.microcreditos.repository.CorrelativoCreditoRepository;
import pe.edu.utp.microcreditos.service.NumeroCreditoService;

@Service
@RequiredArgsConstructor
public class NumeroCreditoServiceImpl implements NumeroCreditoService {

    private static final String PREFIJO = "CRE-";
    private static final String FORMATO_CORRELATIVO = "%08d";

    private final CorrelativoCreditoRepository correlativoCreditoRepository;

    /**
     * Reserva el correlativo en una transacción independiente.
     * Si posteriormente falla la creación del crédito, el número reservado
     * no se reutiliza. Es normal que existan saltos en la numeración cuando
     * una operación financiera se revierte.
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String generarSiguienteNumero() {
        CorrelativoCredito correlativo =
                correlativoCreditoRepository.saveAndFlush(
                        new CorrelativoCredito()
                );

        Long valor = correlativo.getIdCorrelativo();

        if (valor == null || valor <= 0) {
            throw new IllegalStateException(
                    "La base de datos no generó un correlativo válido"
            );
        }

        return PREFIJO + FORMATO_CORRELATIVO.formatted(valor);
    }
}

