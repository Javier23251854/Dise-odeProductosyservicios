package pe.edu.utp.microcreditos.credistock.sync;

import jakarta.validation.constraints.*;
import java.util.Map;

public interface SyncRequests {
  record DraftUpload(
      @NotBlank String actionType,
      @NotNull Map<String, Object> payload,
      @Min(0) long clientTimestamp) {}
}
