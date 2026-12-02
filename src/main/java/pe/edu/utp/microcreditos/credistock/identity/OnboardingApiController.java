package pe.edu.utp.microcreditos.credistock.identity;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import pe.edu.utp.microcreditos.credistock.LabOtpChannel;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/public/onboarding")
public class OnboardingApiController {
    private final OnboardingService s;
    private final RegistrationOtpBudget budget;
    public OnboardingApiController(OnboardingService s,RegistrationOtpBudget budget) { this.s=s;this.budget=budget; }
    
    @GetMapping("/destinations")
    public org.springframework.http.ResponseEntity<Object> destinations() {
        return org.springframework.http.ResponseEntity.ok()
            .cacheControl(org.springframework.http.CacheControl.noStore()).body(s.registrationDestinations());
    }

    @PostMapping("/start")
    public Object start(@Valid @RequestBody OnboardingRequests.Start q,HttpServletRequest request) { return s.start(q,LabOtpChannel.peer(request.getRemoteAddr())); }
    
    @PostMapping("/verify-otp")
    public Object verifyOtp(@Valid @RequestBody OnboardingRequests.VerifyOtp q,HttpServletRequest request) {
        if(!budget.verify(LabOtpChannel.peer(request.getRemoteAddr()),q.sessionId(),q.secretKey()))
            throw new SecurityFault(429,"Demasiados intentos; reintente después");
        return s.verifyOtp(q);
    }
    
    @PostMapping("/submit-data")
    public Object submitData(@Valid @RequestBody OnboardingRequests.SubmitData q) { return s.submitData(q); }
    
    @PostMapping("/finalize")
    public Object finalizeFlow(@Valid @RequestBody OnboardingRequests.Finalize q) { return s.finalizeRegistration(q); }
}

