package pe.edu.utp.microcreditos.credistock;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
@RestControllerAdvice(basePackageClasses=SecureApiController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecureErrors {
    @ExceptionHandler(SecurityFault.class) ResponseEntity<Map<String,Object>> fault(SecurityFault e){return response(e.status(),e.getMessage());}
    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,IllegalArgumentException.class,org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,org.springframework.web.bind.MissingServletRequestParameterException.class})
    ResponseEntity<Map<String,Object>> invalid(Exception e){return response(400,"Solicitud no válida");}
    @ExceptionHandler(DataIntegrityViolationException.class) ResponseEntity<Map<String,Object>> conflict(Exception e){return response(409,"Conflicto con un registro existente o su integridad");}
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class) ResponseEntity<Map<String,Object>> method(HttpRequestMethodNotSupportedException e){return ResponseEntity.status(405).headers(e.getHeaders()).body(Map.of("status",405,"message","Método no permitido"));}
    @ExceptionHandler(Exception.class) ResponseEntity<Map<String,Object>> unexpected(Exception e){return response(500,"No se pudo completar la operación");}
    private ResponseEntity<Map<String,Object>> response(int status,String message){return ResponseEntity.status(status).header("Cache-Control","no-store").body(Map.of("status",status,"message",message));}
}
