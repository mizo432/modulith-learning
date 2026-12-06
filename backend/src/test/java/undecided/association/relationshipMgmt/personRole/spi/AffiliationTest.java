package undecided.association.relationshipMgmt.personRole.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link Affiliation} の単体テストです（UC-AS-PERSON-007）。 */
@Tag("small")
@DisplayName("Affiliationエンティティの単体テスト")
class AffiliationTest {

  private static final LocalDateTime VALID_FROM = LocalDateTime.of(2026, 4, 1, 0, 0);

  private Affiliation primary() {
    return Affiliation.startPrimary(
        SnowflakeId.of(1L), SnowflakeId.of(10L), SnowflakeId.of(100L), "課長", VALID_FROM);
  }

  @Nested
  @DisplayName("startPrimaryメソッドのテスト")
  class StartPrimaryTest {

    @Test
    @DisplayName("終了日の無い主所属が作成されること")
    void shouldCreateOpenEndedPrimaryAffiliation() {
      Affiliation affiliation = primary();

      assertThat(affiliation.getAffiliationId()).isEqualTo(SnowflakeId.of(1L));
      assertThat(affiliation.getEmployeeId()).isEqualTo(SnowflakeId.of(10L));
      assertThat(affiliation.getOrganizationId()).isEqualTo(SnowflakeId.of(100L));
      assertThat(affiliation.getPosition()).isEqualTo("課長");
      assertThat(affiliation.isPrimary()).isTrue();
      assertThat(affiliation.getValidFrom()).isEqualTo(VALID_FROM);
      assertThat(affiliation.getValidTo()).isNull();
    }
  }

  @Nested
  @DisplayName("isEffectiveAtメソッドのテスト")
  class IsEffectiveAtTest {

    @Test
    @DisplayName("有効開始日時ちょうどは有効であること")
    void shouldBeEffectiveAtValidFrom() {
      assertThat(primary().isEffectiveAt(VALID_FROM)).isTrue();
    }

    @Test
    @DisplayName("有効開始日時より前は有効でないこと")
    void shouldNotBeEffectiveBeforeValidFrom() {
      assertThat(primary().isEffectiveAt(VALID_FROM.minusSeconds(1))).isFalse();
    }

    @Test
    @DisplayName("終了日時の直前は有効で、終了日時ちょうどは有効でないこと")
    void shouldBeEffectiveUntilJustBeforeValidTo() {
      Affiliation affiliation = primary();
      LocalDateTime validTo = LocalDateTime.of(2026, 12, 10, 0, 0);
      affiliation.closeAt(validTo);

      assertThat(affiliation.isEffectiveAt(validTo.minusSeconds(1))).isTrue();
      assertThat(affiliation.isEffectiveAt(validTo)).isFalse();
    }
  }

  @Nested
  @DisplayName("closeAtメソッドのテスト")
  class CloseAtTest {

    @Test
    @DisplayName("有効終了日時が設定されること")
    void shouldSetValidTo() {
      Affiliation affiliation = primary();
      LocalDateTime validTo = LocalDateTime.of(2026, 12, 10, 0, 0);

      affiliation.closeAt(validTo);

      assertThat(affiliation.getValidTo()).isEqualTo(validTo);
    }

    @Test
    @DisplayName("有効開始日時と同じ日時で閉じられること")
    void shouldAllowClosingAtValidFrom() {
      Affiliation affiliation = primary();

      affiliation.closeAt(VALID_FROM);

      assertThat(affiliation.getValidTo()).isEqualTo(VALID_FROM);
    }

    @Test
    @DisplayName("有効開始日時より前で閉じようとするとIllegalStateExceptionになり、終了日時は変わらないこと")
    void shouldRejectClosingBeforeValidFrom() {
      Affiliation affiliation = primary();

      assertThatThrownBy(() -> affiliation.closeAt(VALID_FROM.minusDays(1)))
          .isInstanceOf(IllegalStateException.class);
      assertThat(affiliation.getValidTo()).isNull();
    }
  }
}
