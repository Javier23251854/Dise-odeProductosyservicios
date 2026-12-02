package pe.edu.utp.microcreditos.credistock;

import java.util.Arrays;
import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Explicit local visual-lab Gmail transport. Never falls back to printing or storing codes. */
final class GmailOtpDelivery {
    private final JavaMailSender sender;
    private final String from;
    private final String demoTo;
    GmailOtpDelivery(JavaMailSender sender,String from,String demoTo) {
        this.sender=sender;this.from=from;this.demoTo=demoTo;
    }
    static boolean email(String value) {
        return value != null && value.length()<=80 &&
            value.matches("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+");
    }
    static GmailOtpDelivery configure(Environment env) {
        if(!env.getProperty("medudhai.lab.gmail-otp-enabled",Boolean.class,false))return null;
        var profiles=Set.copyOf(Arrays.asList(env.getActiveProfiles()));
        if(!profiles.equals(Set.of("test","test-postgres")) ||
            !env.getProperty("medudhai.lab.enabled",Boolean.class,false) ||
            !"127.0.0.1".equals(env.getProperty("server.address")) ||
            !env.getProperty("server.ssl.enabled",Boolean.class,false) ||
            env.getProperty("medudhai.lab.direct-login-fixture",Boolean.class,false) ||
            !"simulated".equals(env.getProperty("app.integrations.mode")))
            throw new IllegalStateException("Gmail OTP is only authorized in the isolated HTTPS visual lab");
        String user=env.getProperty("MEDUDHAI_LAB_GMAIL_OTP_USER","");
        String pass=env.getProperty("MEDUDHAI_LAB_GMAIL_OTP_PASSWORD","").replace(" ","");
        String demo=env.getProperty("MEDUDHAI_LAB_GMAIL_OTP_DEMO_TO",user);
        if(!email(user) || !email(demo) || pass.length()!=16)
            throw new IllegalStateException("Configure the Gmail account and its 16-character app password");
        var smtp=new JavaMailSenderImpl();
        smtp.setHost("smtp.gmail.com");smtp.setPort(587);smtp.setUsername(user);smtp.setPassword(pass);
        smtp.setDefaultEncoding("UTF-8");
        var props=smtp.getJavaMailProperties();
        props.setProperty("mail.smtp.auth","true");
        props.setProperty("mail.smtp.starttls.enable","true");
        props.setProperty("mail.smtp.starttls.required","true");
        props.setProperty("mail.smtp.ssl.checkserveridentity","true");
        props.setProperty("mail.smtp.connectiontimeout","10000");
        props.setProperty("mail.smtp.timeout","10000");
        props.setProperty("mail.smtp.writetimeout","10000");
        props.setProperty("mail.debug","false");
        return new GmailOtpDelivery(smtp,user,demo);
    }
    boolean send(String purpose,String destination,String code,long expires) {
        if(!Set.of(LabOtpChannel.LOGIN,LabOtpChannel.REGISTRATION).contains(purpose)
            || code==null || !code.matches("[0-9]{6}") || expires<=System.currentTimeMillis())return false;
        String to=destination;
        if(LabOtpChannel.LOGIN.equals(purpose) && destination!=null &&
            destination.matches("(comercio|proveedor|analista|admin|auditor)-[ab]"))to=demoTo;
        if(!email(to))return false;
        var message=new SimpleMailMessage();
        message.setFrom(from);message.setTo(to);
        message.setSubject("MeduDHAI | Código de seguridad");
        message.setText("MeduDHAI\n\nTu código para "+
            (LabOtpChannel.LOGIN.equals(purpose)?"iniciar sesión":"verificar tu correo de registro")+
            " es: "+code+"\n\nEs de un solo uso. No lo compartas.\n"+
            "Si no solicitaste este código, ignora este mensaje.\n\nEntorno local de pruebas MeduDHAI.");
        try {sender.send(message);return expires>System.currentTimeMillis();}
        catch(org.springframework.mail.MailException ex){return false;}
    }
}
