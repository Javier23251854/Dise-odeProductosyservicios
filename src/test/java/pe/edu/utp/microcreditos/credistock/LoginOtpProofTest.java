package pe.edu.utp.microcreditos.credistock;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class LoginOtpProofTest {
    @TempDir Path dir;
    private KeyRing ring(boolean otp, boolean repeated, boolean rotate) throws Exception {
        Properties p = new Properties();
        for (String purpose : List.of("enc","index","audit")) {
            p.setProperty("active."+purpose,"v1");
            p.setProperty("key."+purpose+".v1",Base64.getEncoder().encodeToString(CryptoSupport.random(32)));
        }
        if (otp) {
            p.setProperty("active.otp",rotate?"v2":"v1");
            p.setProperty("key.otp.v1",repeated?p.getProperty("key.enc.v1"):Base64.getEncoder().encodeToString(CryptoSupport.random(32)));
            if (rotate) p.setProperty("key.otp.v2",Base64.getEncoder().encodeToString(CryptoSupport.random(32)));
        }
        Path file=Files.createTempFile(dir,"ring-",".properties");
        try (var out=Files.newOutputStream(file)) { p.store(out,"synthetic fixture"); }
        return new KeyRing(new MockEnvironment().withProperty("credistock.keys.file",file.toString()));
    }
    @Test void generatorHasExactAsciiShape() {
        for(int n=0;n<512;n++) assertTrue(LoginOtpProof.generate().matches("[0-9]{6}"));
    }
    @Test void macBindsCodeChallengeAccountAndEntity() throws Exception {
        var k=ring(true,false,false); String id=CryptoSupport.token();
        String mac=LoginOtpProof.digest(k,"v1",id,"account-a","tenant-a","000042");
        assertTrue(mac.matches("[0-9a-f]{64}"));
        assertTrue(CryptoSupport.equal(mac,LoginOtpProof.digest(k,"v1",id,"account-a","tenant-a","000042")));
        assertFalse(CryptoSupport.equal(mac,LoginOtpProof.digest(k,"v1",id,"account-a","tenant-a","000043")));
        assertFalse(CryptoSupport.equal(mac,LoginOtpProof.digest(k,"v1",CryptoSupport.token(),"account-a","tenant-a","000042")));
        assertFalse(CryptoSupport.equal(mac,LoginOtpProof.digest(k,"v1",id,"account-b","tenant-a","000042")));
        assertFalse(CryptoSupport.equal(mac,LoginOtpProof.digest(k,"v1",id,"account-a","tenant-b","000042")));
        assertFalse(CryptoSupport.equal(mac,CryptoSupport.hash("000042")));
    }
    @Test void versionIsBoundAndOldKeyCanStillVerify() throws Exception {
        var k=ring(true,false,true);String id=CryptoSupport.token();
        assertEquals("v2",k.active("otp"));
        var first=LoginOtpProof.digest(k,"v1",id,"a","e","012345");
        assertEquals(first,LoginOtpProof.digest(k,"v1",id,"a","e","012345"));
        assertNotEquals(first,LoginOtpProof.digest(k,"v2",id,"a","e","012345"));
    }
    @Test void missingOtpPurposeCannotUseLegacyKey() throws Exception {
        var k=ring(false,false,false);
        assertTrue(k.versions("otp").isEmpty());
        assertEquals(503,assertThrows(SecurityFault.class,()->LoginOtpProof.digest(k,"v1",CryptoSupport.token(),"a","e","012345")).status());
    }
    @Test void rejectsReusedKeyMaterial() {
        assertThrows(IllegalStateException.class,()->ring(true,true,false));
    }
    @Test void invalidCodeCannotBeSigned() throws Exception {
        var k=ring(true,false,false);
        for (String bad : List.of("12345","1234567","１２３４５６","12345a"," 12345"))
            assertEquals(400,assertThrows(SecurityFault.class,()->LoginOtpProof.digest(k,"v1",CryptoSupport.token(),"a","e",bad)).status());
    }

    @Test void boundProofSeparatesRevisionRoleAndHistoricalFormat() throws Exception {
        var k=ring(true,false,false);String id=CryptoSupport.token();
        String mac=LoginOtpProof.digestBound(k,"v1",id,"a","e",1,"COMERCIO","012345");
        assertEquals(mac,LoginOtpProof.digestBound(k,"v1",id,"a","e",1,"COMERCIO","012345"));
        assertNotEquals(mac,LoginOtpProof.digestBound(k,"v1",id,"a","e",2,"COMERCIO","012345"));
        assertNotEquals(mac,LoginOtpProof.digestBound(k,"v1",id,"a","e",1,"ANALISTA","012345"));
        assertNotEquals(mac,LoginOtpProof.digest(k,"v1",id,"a","e","012345"));
    }

    @Test void composedMfaProofCannotBeInterpretedAsEmailOnly() throws Exception {
        var k=ring(true,false,true);String id=CryptoSupport.token();
        String mac=LoginOtpProof.digestBoundMfa(k,"v1",id,"a","e",1,"ENTIDAD_ADMIN","012345");
        assertEquals(mac,LoginOtpProof.digestBoundMfa(k,"v1",id,"a","e",1,"ENTIDAD_ADMIN","012345"));
        assertNotEquals(mac,LoginOtpProof.digestBound(k,"v1",id,"a","e",1,"ENTIDAD_ADMIN","012345"));
        assertNotEquals(mac,LoginOtpProof.digestBoundMfa(k,"v1",id,"a","e",2,"ENTIDAD_ADMIN","012345"));
        assertNotEquals(mac,LoginOtpProof.digestBoundMfa(k,"v1",id,"a","e",1,"ANALISTA","012345"));
        assertNotEquals(mac,LoginOtpProof.digestBoundMfa(k,"v2",id,"a","e",1,"ENTIDAD_ADMIN","012345"));
        assertNotEquals(mac,LoginOtpProof.digestBoundMfa(k,"v1",id,"a","e",1,"ENTIDAD_ADMIN","012346"));
    }
}
