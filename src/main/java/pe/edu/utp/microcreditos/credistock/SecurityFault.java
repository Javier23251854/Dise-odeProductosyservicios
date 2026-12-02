package pe.edu.utp.microcreditos.credistock;
public class SecurityFault extends RuntimeException {
    private final int status;
    public SecurityFault(int status, String message) { super(message); this.status = status; }
    public int status() { return status; }
    public static SecurityFault denied() { return new SecurityFault(403, "Operación no autorizada"); }
    public static SecurityFault invalid() { return new SecurityFault(401, "Credenciales o sesión no válidas"); }
    public static SecurityFault missing() { return new SecurityFault(404, "Recurso no disponible"); }
}
