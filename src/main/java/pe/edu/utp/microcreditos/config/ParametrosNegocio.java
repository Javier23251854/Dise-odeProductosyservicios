package pe.edu.utp.microcreditos.config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component

public class ParametrosNegocio {

    @Value("${negocio.mora.factor-por-dia:2.0}")
    private double factorMoraPorDia;

    @Value("${negocio.mora.porcentaje-saldo:0.03}")
    private double porcentajeMoraSaldo;

    @Value("${negocio.evaluacion.puntaje-minimo:60}")
    private int puntajeMinimoAprobatorio;

    @Value("${negocio.evaluacion.ratio-cuota-ingreso:0.40}")
    private double ratioCuotaIngreso;

    @Value("${negocio.mora.usar-estrategia-porcentual:false}")
    private boolean usarEstrategiaPorcentual;

    public double getFactorMoraPorDia() {
        return factorMoraPorDia;
    }

    public double getPorcentajeMoraSaldo() {
        return porcentajeMoraSaldo;
    }

    public int getPuntajeMinimoAprobatorio() {
        return puntajeMinimoAprobatorio;
    }

    public double getRatioCuotaIngreso() {
        return ratioCuotaIngreso;
    }

    public boolean isUsarEstrategiaPorcentual() {
        return usarEstrategiaPorcentual;
    }
}