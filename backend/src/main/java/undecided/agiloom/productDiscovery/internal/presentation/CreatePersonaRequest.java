package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.Persona;

/** ペルソナ作成リクエスト（UC-DIS-017）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreatePersonaRequest {
  @NotBlank
  @Size(max = Persona.NAME_MAX_LENGTH)
  private String name;

  @NotBlank
  @Size(max = Persona.USER_PROFILE_MAX_LENGTH)
  private String userProfile;

  @Size(max = Persona.NEEDS_MAX_LENGTH)
  private String needs;

  @Size(max = Persona.USAGE_CONTEXT_MAX_LENGTH)
  private String usageContext;

  @Size(max = Persona.ASSUMPTIONS_MAX_LENGTH)
  private String assumptions;

  @Size(max = Persona.RATIONALE_MAX_LENGTH)
  private String rationale;
}
