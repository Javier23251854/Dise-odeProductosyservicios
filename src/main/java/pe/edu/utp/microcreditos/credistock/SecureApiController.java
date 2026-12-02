package pe.edu.utp.microcreditos.credistock;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.*;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
@RestController
@RequestMapping("/api/credistock/v1")
@Tag(name="CrediStock B03: acceso y datos protegidos",description="Entorno sintético; token Bearer propio de CrediStock")
@SecurityScheme(name="credistockBearer",type=SecuritySchemeType.HTTP,scheme="bearer",bearerFormat="opaque")
@SecurityRequirement(name="credistockBearer")
public class SecureApiController {
    private final AccountSessions sessions;private final ProtectedRecords records;
    private final PersistentLoginFlow loginFlow; private final boolean directFixture;
    private final BrowserSessionTransport browser;
    public SecureApiController(AccountSessions sessions,ProtectedRecords records,PersistentLoginFlow loginFlow,Environment env,BrowserSessionTransport browser){
        this.sessions=sessions;this.records=records;this.loginFlow=loginFlow;this.browser=browser;
        var active=new HashSet<>(Arrays.asList(env.getActiveProfiles()));
        directFixture=Set.of(Set.of("test"),Set.of("test-postgres"),Set.of("test","test-postgres")).contains(active)
            && env.getProperty("medudhai.lab.enabled",Boolean.class,false)
            && env.getProperty("medudhai.lab.direct-login-fixture",Boolean.class,false);
    }
    public record Login(@NotBlank @Size(max=80) String username,@NotBlank @Size(max=128) String password,@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{1,36}") String entityId,@Size(max=6) String otp){}
    public record Token(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token){}
    public record Password(@NotBlank @Size(min=12,max=128) String password){}
    public record Code(@NotBlank @Pattern(regexp="[0-9]{6}") String code){}
    public record Invite(@NotBlank @Pattern(regexp="[a-z0-9._-]{3,80}") String username,@NotBlank @Size(max=30) String role){}
    public record Activate(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token,@NotBlank @Size(min=12,max=128) String password){}
    public record Recover(@NotBlank @Size(max=80) String username,@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String recoveryCode,@NotBlank @Size(min=12,max=128) String password){}
    public record ChangePassword(@NotBlank @Size(max=128) String oldPassword,@NotBlank @Size(min=12,max=128) String newPassword){}
    public record EvidenceInput(@NotBlank @Size(max=36) String commerceId,@NotBlank @Pattern(regexp="[0-9]{8}") String dni,@NotBlank @Size(max=100) String nombre,@NotNull Boolean synthetic){}
    public record EvidenceUpdate(@NotBlank @Pattern(regexp="[0-9]{8}") String dni,@NotBlank @Size(max=100) String nombre,@Min(0) long expectedVersion,@NotNull Boolean synthetic){}
    public record Consent(@NotBlank @Size(max=50) String purpose,@NotBlank @Size(max=30) String noticeVersion,@NotNull Boolean granted){}
    public record Privacy(@NotBlank @Size(max=30) String type){}
    
    public record StartLogin(@Size(max=80) String username, @Size(max=128) String password){}
    public record FinalizeLogin(@Size(max=100) String tempSessionId, @Size(max=32) String code,@Size(max=32) String totp){
        public FinalizeLogin(String tempSessionId,String code){this(tempSessionId,code,null);}
        @Override public String toString(){return "FinalizeLogin[redacted]";}
    }

    @PostMapping("/auth/start-login") public Map<String,Object> startLogin(@Valid @RequestBody StartLogin r,HttpServletRequest request){
        browser.guard(request,true);
        return loginFlow.start(LabOtpChannel.peer(request.getRemoteAddr()),r.username(),r.password());
    }
    @PostMapping("/auth/finalize-login") public BrowserSessionTransport.Access finalizeLogin(@Valid @RequestBody FinalizeLogin r,HttpServletRequest request,HttpServletResponse response){
        browser.guard(request,true);
        return browser.publish(loginFlow.finish(LabOtpChannel.peer(request.getRemoteAddr()),r.tempSessionId(),r.code(),r.totp()),response);
    }
    @PostMapping("/auth/login") public AccountSessions.Tokens login(@Valid @RequestBody Login r){
        if(!directFixture)throw SecurityFault.missing();
        return sessions.login(r.username(),r.password(),r.entityId(),r.otp());
    }
    @PostMapping("/auth/refresh") public AccountSessions.Tokens refresh(@Valid @RequestBody Token r){
        if(!directFixture)throw SecurityFault.missing();
        return sessions.refreshFixture(r.token());
    }
    @GetMapping("/auth/browser/csrf") public Map<String,String> csrf(HttpServletRequest req){
        browser.guard(req,false);return Map.of("csrfToken",browser.proof(browser.read(req)));
    }
    @PostMapping("/auth/browser/refresh") public BrowserSessionTransport.Access browserRefresh(HttpServletRequest req,HttpServletResponse res){
        String token=browser.authorize(req);
        try{return browser.publish(sessions.refreshBrowser(token),res);}
        catch(SecurityFault ex){if(ex.status()==401)browser.clear(res);throw ex;}
    }
    @PostMapping("/auth/browser/logout") public Map<String,String> browserLogout(HttpServletRequest req,HttpServletResponse res){
        String token=browser.authorize(req);
        sessions.logoutBrowser(token);browser.clear(res);return Map.of("status","REVOKED");
    }
    @PostMapping("/auth/activate") public AccountSessions.Activation activate(@Valid @RequestBody Activate r){return sessions.activate(r.token(),r.password());}
    @PostMapping("/auth/recover") public AccountSessions.Activation recover(@Valid @RequestBody Recover r){return sessions.recover(r.username(),r.recoveryCode(),r.password());}
    @PostMapping("/session/logout") public Map<String,String> logout(){sessions.logout();return Map.of("status","REVOKED");}
    @GetMapping("/session/me") public Identity me(){return sessions.me();}
    @PostMapping("/session/recovery-code") public AccountSessions.Activation recoveryCode(){return sessions.recoveryCode();}
    @PostMapping("/session/password") public AccountSessions.Activation change(@Valid @RequestBody ChangePassword r){return sessions.changePassword(r.oldPassword(),r.newPassword());}
    @PostMapping("/session/mfa/enroll") public Map<String,String> enroll(@Valid @RequestBody Password r){return Map.of("secretBase32",sessions.enrollMfa(r.password()),"algorithm","SHA1","digits","6","periodSeconds","30");}
    @PostMapping("/session/mfa/verify") public Map<String,String> verifyMfa(@Valid @RequestBody Code r){sessions.confirmMfa(r.code());return Map.of("status","MFA_VERIFIED");}
    @PostMapping("/accounts/invitations") public Map<String,String> invite(@Valid @RequestBody Invite r){return Map.of("invitationToken",sessions.invite(r.username(),r.role()));}
    @PostMapping("/accounts/{id}/suspend") public Map<String,String> suspend(@PathVariable String id){sessions.suspendMembership(id);return Map.of("status","SUSPENDED");}
    @GetMapping("/commerces") public List<Map<String,Object>> commerces(){return records.commerces();}
    @GetMapping("/evidence") public List<Map<String,Object>> list(){return records.list();}
    @PostMapping("/evidence") public ProtectedRecords.Evidence create(@Valid @RequestBody EvidenceInput r){return records.create(r.commerceId(),r.dni(),r.nombre(),r.synthetic());}
    @GetMapping("/evidence/{id}") public ProtectedRecords.Evidence read(@PathVariable String id){return records.read(id,false);}
    @PutMapping("/evidence/{id}") public ProtectedRecords.Evidence update(@PathVariable String id,@Valid @RequestBody EvidenceUpdate r){return records.update(id,r.dni(),r.nombre(),r.expectedVersion(),r.synthetic());}
    @GetMapping("/evidence/{id}/export") public ProtectedRecords.Evidence export(@PathVariable String id){return records.read(id,true);}
    @PostMapping("/evidence/{id}/reencrypt") public ProtectedRecords.Evidence rotate(@PathVariable String id){return records.rotate(id);}
    @GetMapping("/privacy/notice") public Map<String,Object> notice(){return Map.of("version","PRIV-SIM-1","status","SIMULACION","optionalPurpose","MARKETING","text","Uso opcional para comunicaciones comerciales. Rechazar o retirar esta finalidad no modifica obligaciones crediticias. Este aviso simulado no habilita tratamiento de datos reales.");}
    @PostMapping("/privacy/consents") public Map<String,String> consent(@Valid @RequestBody Consent r){return Map.of("id",records.consent(r.purpose(),r.noticeVersion(),r.granted()));}
    @GetMapping("/privacy/consents") public List<Map<String,Object>> consents(){return records.consents();}
    @PostMapping("/privacy/requests") public Map<String,String> privacy(@Valid @RequestBody Privacy r){return Map.of("id",records.privacyRequest(r.type()),"status","RECIBIDA");}
    @GetMapping("/privacy/requests") public List<Map<String,Object>> privacyRequests(){return records.privacyRequests();}
    @GetMapping("/audit/events") public List<Map<String,Object>> events(){return records.events();}
    @GetMapping("/audit/checkpoint") public AuditTrail.Checkpoint checkpoint(){return records.checkpoint();}
    @PostMapping("/audit/verify") public Map<String,Boolean> auditVerify(@Valid @RequestBody AuditTrail.Checkpoint r){return Map.of("valid",records.verify(r));}
}
