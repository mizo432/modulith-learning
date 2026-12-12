package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("small")
@DisplayName("バックログ候補の種類（UC-SR-010、INF-SR-07 #3）の単体テスト")
class BacklogCandidateTypeTest {

  @Test
  @DisplayName("候補の種類はStory・Feature・Epicの3種類だけをコード値で表す（INF-SR-07 #3、ADR-003）")
  void shouldDefineThreeCandidateTypeCodes() {
    assertThat(BacklogCandidateType.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder("STORY", "FEATURE", "EPIC");
  }

  @ParameterizedTest(name = "{0} のコード値は種類列の最大文字数に収まる")
  @EnumSource(BacklogCandidateType.class)
  @DisplayName("すべての種類のコード値が種類列の最大文字数（BacklogCandidate.TYPE_MAX_LENGTH）に収まる（ADR-002）")
  void allTypeCodesFitInColumn(BacklogCandidateType type) {
    assertThat(type.name().length()).isLessThanOrEqualTo(BacklogCandidate.TYPE_MAX_LENGTH);
  }
}
