package pe.edu.utp.microcreditos.credistock.identity;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static pe.edu.utp.microcreditos.credistock.identity.BasicIdentityScreening.Decision.*;
class BasicIdentityScreeningTest {
    private final JsonMapper mapper=JsonMapper.builder().build();
    private final String valid="""
      {"schema":"medudhai.basic-screening.v3","status":"BASIC_CHECKS_PASSED","reason":"DOCUMENT_DATA_CONSISTENT",
       "checks":{"images":true,"faceDetected":true,"dniMatch":true,"nameMatch":true,"dobMatch":true,"faceMatch":true},
       "details":{"selfie":"PASS","front":"PASS","back":"PASS","faceDetected":"PASS","dniMatch":"PASS","nameMatch":"PASS","dobMatch":"PASS","faceMatch":"PASS"},
       "identityVerified":false,"allowNonSynthetic":false}
      """;
    private BasicIdentityScreening.Decision read(String s,int code){return BasicIdentityScreening.interpret(mapper.readTree(s),code);}
    @Test void acceptsExactBasicContract(){assertEquals(BASIC_CHECKS_PASSED,read(valid,0));}
    @Test void rejectsClaimOfIdentity(){assertEquals(UNAVAILABLE,read(valid.replace("\"identityVerified\":false","\"identityVerified\":true"),0));}
    @Test void rejectsCommercialPromotion(){assertEquals(UNAVAILABLE,read(valid.replace("\"allowNonSynthetic\":false","\"allowNonSynthetic\":true"),0));}
    @Test void rejectsFalseCheck(){assertEquals(UNAVAILABLE,read(valid.replace("\"dobMatch\":true","\"dobMatch\":false"),0));}
    @Test void rejectsWrongSchema(){assertEquals(UNAVAILABLE,read(valid.replace("screening.v3","screening.v1"),0));}
    @Test void rejectsNonzeroExit(){assertEquals(UNAVAILABLE,read(valid,2));}
    @Test void rejectsExtraPersonalData(){assertEquals(UNAVAILABLE,read(valid.replace("\"identityVerified\":false","\"identityVerified\":false,\"extractedText\":\"fixture\""),0));}
    private String review(){return valid.replace("BASIC_CHECKS_PASSED","REVIEW_REQUIRED")
        .replace("DOCUMENT_DATA_CONSISTENT","DOCUMENT_FIELDS_NOT_CONFIRMED")
        .replace("\"dobMatch\":true","\"dobMatch\":false")
        .replace("\"dobMatch\":\"PASS\"","\"dobMatch\":\"MISMATCH\"");}
    @Test void preservesReview(){assertEquals(REVIEW_REQUIRED,read(review(),0));}
    @Test void reportsIndividualFieldMismatch(){
        var result=BasicIdentityScreening.interpretReport(mapper.readTree(review()),0);
        assertEquals("MISMATCH",result.details().get("dobMatch"));
        assertEquals("PASS",result.details().get("dniMatch"));
        assertEquals("DOCUMENT_FIELDS_NOT_CONFIRMED",result.reason());
    }
    @Test void rejectsUnknownReasonAndDetails(){
        assertEquals(UNAVAILABLE,read(review().replace("DOCUMENT_FIELDS_NOT_CONFIRMED","PRIVATE_OCR_TEXT"),0));
        assertEquals(UNAVAILABLE,read(review().replace("MISMATCH","PRIVATE_OCR_TEXT"),0));
    }
    @Test void rejectsContradictoryBooleanAndDiagnostic(){
        assertEquals(UNAVAILABLE,read(valid.replace("\"dobMatch\":\"PASS\"","\"dobMatch\":\"UNREADABLE\""),0));
    }
    @Test void rejectsDocumentPassWithoutFaceComparison(){
        assertEquals(UNAVAILABLE,read(valid.replace("\"faceMatch\":true","\"faceMatch\":false")
            .replace("\"faceMatch\":\"PASS\"","\"faceMatch\":\"MISMATCH\""),0));
    }
    @Test void returnsFaceMismatchReport(){
        String mismatch=valid.replace("BASIC_CHECKS_PASSED","REVIEW_REQUIRED").replace("DOCUMENT_DATA_CONSISTENT","FACE_NOT_CONFIRMED")
            .replace("\"faceMatch\":true","\"faceMatch\":false").replace("\"faceMatch\":\"PASS\"","\"faceMatch\":\"MISMATCH\"");
        var report=BasicIdentityScreening.interpretReport(mapper.readTree(mismatch),0);
        assertEquals(REVIEW_REQUIRED,report.decision());assertEquals("MISMATCH",report.details().get("faceMatch"));
    }
    @Test void missingExecutableFailsClosed(){assertEquals(UNAVAILABLE,new BasicIdentityScreening(mapper,"","").run(java.util.Map.of()));}
}
