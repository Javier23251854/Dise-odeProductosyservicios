package pe.edu.utp.microcreditos.credistock;

import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/public/lab/otp")
class LabOtpController {
    private final LabOtpChannel channel;
    LabOtpController(LabOtpChannel channel){this.channel=channel;}
    @GetMapping("/{purpose}/{id}")
    ResponseEntity<Map<String,String>> read(@PathVariable String purpose,@PathVariable String id,
        @RequestHeader(value="X-MeduDHAI-OTP-Executor",required=false) String token,HttpServletRequest request){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(Map.of("code",channel.read(LabOtpChannel.peer(request.getRemoteAddr()),token,purpose,id)));
    }
}
