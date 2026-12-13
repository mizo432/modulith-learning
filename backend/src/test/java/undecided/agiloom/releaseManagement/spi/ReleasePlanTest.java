package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース計画（INF-AD-01）の集約の単体テスト（UC-AD-001・UC-AD-002）。
 *
 * <p>最大文字数は ReleasePlan の定数を基準に組み立て、数値を直書きしない（ADR-002）。文字数は 1 文字が複数バイトになる
 * 全角文字で数え、バイト数で数える誤りを検出する（項目辞書 1.3 最大長は文字数）。
 */
@Tag("small")
@DisplayName("リリース計画（INF-AD-01）の単体テスト（UC-AD-001・UC-AD-002）")
class ReleasePlanTest {

  private static final SnowflakeId ID = SnowflakeId.of(9001L);
  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final String NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final String DEPENDENCIES = "認証基盤 2.0 のリリース後に実施する";
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 10, 0);

  private static ReleasePlan plan(String name, String targetVersion, @Nullable String dependencies) {
    return ReleasePlan.plan(
        ID, PRODUCT_ID, name, targetVersion, PLANNED_DATE, dependencies, CREATED_BY, NOW);
  }

  @Nested
  @DisplayName("計画する（UC-AD-001 基本フロー3〜5）")
  class Plan {

    @Test
    @DisplayName("入力した内容と作成者・作成日時を保持し、状態は計画中（PLANNED）になる")
    void shouldHoldInputAndStartAsPlanned() {
      ReleasePlan plan = plan(NAME, TARGET_VERSION, DEPENDENCIES);

      assertThat(plan.getId()).isEqualTo(ID);
      assertThat(plan.getProductId()).isEqualTo(PRODUCT_ID);
      assertThat(plan.getName()).isEqualTo(NAME);
      assertThat(plan.getTargetVersion()).isEqualTo(TARGET_VERSION);
      assertThat(plan.getPlannedDate()).isEqualTo(PLANNED_DATE);
      assertThat(plan.getDependencies()).isEqualTo(DEPENDENCIES);
      assertThat(plan.getStatus()).isEqualTo(ReleasePlanStatus.PLANNED);
      assertThat(plan.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(plan.getCreatedAt()).isEqualTo(NOW);
      assertThat(plan.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("依存関係を省略（null）しても計画できる（INF-AD-01 依存関係は任意）")
    void shouldAllowMissingDependencies() {
      ReleasePlan plan = plan(NAME, TARGET_VERSION, null);

      assertThat(plan.getDependencies()).isNull();
      assertThat(plan.getStatus()).isEqualTo(ReleasePlanStatus.PLANNED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　\t"})
    @DisplayName("空白だけの依存関係は未入力として null で保持する（項目辞書 1.3 任意項目は NULL、空文字は保持しない）")
    void shouldNormalizeBlankDependenciesToNull(String blank) {
      ReleasePlan plan = plan(NAME, TARGET_VERSION, blank);

      assertThat(plan.getDependencies()).isNull();
    }
  }

  @Nested
  @DisplayName("必須項目（UC-AD-001 代替フロー3a・制約1）")
  class Required {

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　"})
    @DisplayName("リリース名が空白のとき、IllegalArgumentExceptionになる")
    void shouldRejectBlankName(String blank) {
      assertThatThrownBy(() -> plan(blank, TARGET_VERSION, DEPENDENCIES))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　"})
    @DisplayName("対象バージョンが空白のとき、IllegalArgumentExceptionになる")
    void shouldRejectBlankTargetVersion(String blank) {
      assertThatThrownBy(() -> plan(NAME, blank, DEPENDENCIES))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("計画日付がnullのとき、計画できない")
    void shouldRejectMissingPlannedDate() {
      assertThatThrownBy(
              () ->
                  ReleasePlan.plan(
                      ID, PRODUCT_ID, NAME, TARGET_VERSION, null, DEPENDENCIES, CREATED_BY,
                      NOW))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
    }

    @Test
    @DisplayName("作成者がnullのとき、計画できない（INF-AD-01 作成者は必須）")
    void shouldRejectMissingCreatedBy() {
      assertThatThrownBy(
              () ->
                  ReleasePlan.plan(
                      ID, PRODUCT_ID, NAME, TARGET_VERSION, PLANNED_DATE, DEPENDENCIES, null,
                      NOW))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
    }

    @Test
    @DisplayName("プロダクトIDがnullのとき、計画できない（計画D7）")
    void shouldRejectMissingProductId() {
      assertThatThrownBy(
              () ->
                  ReleasePlan.plan(
                      ID, null, NAME, TARGET_VERSION, PLANNED_DATE, DEPENDENCIES, CREATED_BY,
                      NOW))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("最大文字数（計画D3〜D5、ADR-002）")
  class MaxLength {

    @Test
    @DisplayName("最大文字数の定数はリリース名100・対象バージョン100・依存関係1000である（計画D3〜D5）")
    void shouldDefineMaxLengths() {
      assertThat(ReleasePlan.NAME_MAX_LENGTH).isEqualTo(100);
      assertThat(ReleasePlan.TARGET_VERSION_MAX_LENGTH).isEqualTo(100);
      assertThat(ReleasePlan.DEPENDENCIES_MAX_LENGTH).isEqualTo(1000);
    }

    @Test
    @DisplayName("最大文字数ちょうどの全角文字は受け付ける")
    void shouldAcceptMaxLength() {
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH);
      String targetVersion = "あ".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH);
      String dependencies = "あ".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH);

      ReleasePlan plan = plan(name, targetVersion, dependencies);

      assertThat(plan.getName()).isEqualTo(name);
      assertThat(plan.getTargetVersion()).isEqualTo(targetVersion);
      assertThat(plan.getDependencies()).isEqualTo(dependencies);
    }

    @Test
    @DisplayName("リリース名が最大文字数を1文字超えるとき、IllegalArgumentExceptionになる")
    void shouldRejectTooLongName() {
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH + 1);

      assertThatThrownBy(() -> plan(name, TARGET_VERSION, DEPENDENCIES))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("対象バージョンが最大文字数を1文字超えるとき、IllegalArgumentExceptionになる")
    void shouldRejectTooLongTargetVersion() {
      String targetVersion = "あ".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH + 1);

      assertThatThrownBy(() -> plan(NAME, targetVersion, DEPENDENCIES))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("依存関係が最大文字数を1文字超えるとき、IllegalArgumentExceptionになる")
    void shouldRejectTooLongDependencies() {
      String dependencies = "あ".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH + 1);

      assertThatThrownBy(() -> plan(NAME, TARGET_VERSION, dependencies))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("更新する（UC-AD-002 基本フロー4〜6）")
  class Update {

    // 更新前の値と取り違えを検出できるよう、すべて計画時と別の値にする
    private static final String NEW_NAME = "2027年2月リリース";
    private static final String NEW_TARGET_VERSION = "1.3.0";
    private static final LocalDate NEW_PLANNED_DATE = LocalDate.of(2027, 2, 20);
    private static final String NEW_DEPENDENCIES = "決済基盤 3.1 のリリース後に実施する";
    private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 20, 15, 45);

    private ReleasePlan planned() {
      return plan(NAME, TARGET_VERSION, DEPENDENCIES);
    }

    @Test
    @DisplayName("リリース名・対象バージョン・計画日付・依存関係を新しい値にし、更新日時を更新する（基本フロー4・6、INF-AD-01 更新日時）")
    void shouldReplaceEditableFieldsAndUpdatedAt() {
      ReleasePlan plan = planned();

      plan.update(NEW_NAME, NEW_TARGET_VERSION, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER);

      assertThat(plan.getName()).isEqualTo(NEW_NAME);
      assertThat(plan.getTargetVersion()).isEqualTo(NEW_TARGET_VERSION);
      assertThat(plan.getPlannedDate()).isEqualTo(NEW_PLANNED_DATE);
      assertThat(plan.getDependencies()).isEqualTo(NEW_DEPENDENCIES);
      assertThat(plan.getUpdatedAt()).isEqualTo(LATER);
    }

    @Test
    @DisplayName("更新しても、ID・プロダクトID・状態・作成者・作成日時は変わらない（更新可能項目はリリース対象・日付・依存関係のみ）")
    void shouldKeepNonEditableFields() {
      ReleasePlan plan = planned();

      plan.update(NEW_NAME, NEW_TARGET_VERSION, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER);

      assertThat(plan.getId()).isEqualTo(ID);
      assertThat(plan.getProductId()).isEqualTo(PRODUCT_ID);
      assertThat(plan.getStatus()).isEqualTo(ReleasePlanStatus.PLANNED);
      assertThat(plan.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(plan.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("依存関係をnullで更新すると、既存の依存関係は消えてnullになる（依存関係は任意、全置換）")
    void shouldClearDependenciesWhenNull() {
      ReleasePlan plan = planned();

      plan.update(NEW_NAME, NEW_TARGET_VERSION, NEW_PLANNED_DATE, null, LATER);

      assertThat(plan.getDependencies()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　\t"})
    @DisplayName("空白だけの依存関係で更新すると、未入力としてnullになる（計画時と同じ正規化）")
    void shouldNormalizeBlankDependenciesToNull(String blank) {
      ReleasePlan plan = planned();

      plan.update(NEW_NAME, NEW_TARGET_VERSION, NEW_PLANNED_DATE, blank, LATER);

      assertThat(plan.getDependencies()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　"})
    @DisplayName("リリース名が空白のとき、IllegalArgumentExceptionになる（代替フロー4a・制約1）")
    void shouldRejectBlankName(String blank) {
      ReleasePlan plan = planned();

      assertThatThrownBy(
              () ->
                  plan.update(blank, NEW_TARGET_VERSION, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　"})
    @DisplayName("対象バージョンが空白のとき、IllegalArgumentExceptionになる（代替フロー4a・制約1）")
    void shouldRejectBlankTargetVersion(String blank) {
      ReleasePlan plan = planned();

      assertThatThrownBy(
              () -> plan.update(NEW_NAME, blank, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("リリース名がnullのとき、更新できない（代替フロー4a・制約1）")
    void shouldRejectMissingName() {
      ReleasePlan plan = planned();

      assertThatThrownBy(
              () ->
                  plan.update(null, NEW_TARGET_VERSION, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
    }

    @Test
    @DisplayName("対象バージョンがnullのとき、更新できない（代替フロー4a・制約1）")
    void shouldRejectMissingTargetVersion() {
      ReleasePlan plan = planned();

      assertThatThrownBy(
              () -> plan.update(NEW_NAME, null, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
    }

    @Test
    @DisplayName("計画日付がnullのとき、更新できない（代替フロー4a・制約1）")
    void shouldRejectMissingPlannedDate() {
      ReleasePlan plan = planned();

      assertThatThrownBy(
              () -> plan.update(NEW_NAME, NEW_TARGET_VERSION, null, NEW_DEPENDENCIES, LATER))
          .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
    }

    @Test
    @DisplayName("リリース名・対象バージョン・依存関係が最大文字数ちょうどの全角文字のとき、更新できる（ADR-002）")
    void shouldAcceptMaxLength() {
      ReleasePlan plan = planned();
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH);
      String targetVersion = "い".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH);
      String dependencies = "う".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH);

      plan.update(name, targetVersion, NEW_PLANNED_DATE, dependencies, LATER);

      assertThat(plan.getName()).isEqualTo(name);
      assertThat(plan.getTargetVersion()).isEqualTo(targetVersion);
      assertThat(plan.getDependencies()).isEqualTo(dependencies);
    }

    @Test
    @DisplayName("リリース名が最大文字数を1文字超えるとき、IllegalArgumentExceptionになる（ADR-002）")
    void shouldRejectTooLongName() {
      ReleasePlan plan = planned();
      String name = "あ".repeat(ReleasePlan.NAME_MAX_LENGTH + 1);

      assertThatThrownBy(
              () ->
                  plan.update(name, NEW_TARGET_VERSION, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("対象バージョンが最大文字数を1文字超えるとき、IllegalArgumentExceptionになる（ADR-002）")
    void shouldRejectTooLongTargetVersion() {
      ReleasePlan plan = planned();
      String targetVersion = "あ".repeat(ReleasePlan.TARGET_VERSION_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> plan.update(NEW_NAME, targetVersion, NEW_PLANNED_DATE, NEW_DEPENDENCIES, LATER))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("依存関係が最大文字数を1文字超えるとき、IllegalArgumentExceptionになる（ADR-002）")
    void shouldRejectTooLongDependencies() {
      ReleasePlan plan = planned();
      String dependencies = "あ".repeat(ReleasePlan.DEPENDENCIES_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> plan.update(NEW_NAME, NEW_TARGET_VERSION, NEW_PLANNED_DATE, dependencies, LATER))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
