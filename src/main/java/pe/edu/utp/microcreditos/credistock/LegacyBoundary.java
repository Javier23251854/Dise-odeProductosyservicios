package pe.edu.utp.microcreditos.credistock;
import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.core.env.*;
import org.springframework.web.filter.OncePerRequestFilter;
@Configuration
public class LegacyBoundary {
    @Bean FilterRegistrationBean<OncePerRequestFilter> legacyBoundaryFilter(Environment env){
        boolean enabled=env.getProperty("app.legacy.enabled",Boolean.class,false);
        if(enabled && (!env.acceptsProfiles(Profiles.of("demo","test"))
                || (!env.acceptsProfiles(Profiles.of("test")) && !env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:")))) {
            throw new IllegalStateException("El legado sin entidad solo se permite en demo/pruebas aisladas");
        }
        var filter=new OncePerRequestFilter(){
            @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{
                String path=req.getRequestURI();
                boolean legacy=(path.startsWith("/api/") && !path.startsWith("/api/credistock/v1/") && !path.startsWith("/api/credistock/definiciones/")) || path.equals("/graphql") || path.startsWith("/app") || path.startsWith("/h2-console");
                if(!enabled && legacy){SecureConfiguration.error(res,410,"Flujo legado pendiente de migracin por entidad");return;}
                chain.doFilter(req,res);
            }
        };
        var registration=new FilterRegistrationBean<OncePerRequestFilter>(filter);registration.setOrder(-110);return registration;
    }
}
