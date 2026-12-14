package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
 * リリースノート（INF-AD-02）の単体テスト（UC-AD-004）。
 *
 * <p>最大文字数は ReleaseNote の定数を基準に組み立て、数値を直書きしない（ADR-002）。文字数は 1 文字が複数バイトになる全角文字で
 * 数え、バイト数で数える誤りを検出する。
 */
@Tag("small")
@DisplayName("リリースノート（INF-AD-02）の単体テスト（UC-AD-004）")
class ReleaseNoteTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId ID = SnowflakeId.of(9101L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final String CHANGES = "ログイン画面の表示速度を改善した";
  private static final String KNOWN_ISSUES = "Safari 16 で一覧の並び順が崩れることがある";
  private static final String UPGRADE_INSTRUCTIONS = "キャッシュを削除してから再ログインする";
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

  private static ReleaseNote create(
      String changes, @Nullable String knownIssues, @Nullable String upgradeInstructions) {
    return ReleaseNote.create(
        ID, RELEASE_PLAN_ID, changes, knownIssues, upgradeInstructions, CREATED_BY, NOW);
  }

  @Nested
  @DisplayName("作成する（基本フロー3〜5）")
  class Create {

    @Test
    @DisplayName("入力した内容・計画ID・作成者・作成日時を保持する")
    void shouldHoldInput() {
      ReleaseNote note = create(CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);

      assertThat(note.getId()).isEqualTo(ID);
      assertThat(note.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(note.getChanges()).isEqualTo(CHANGES);
      assertThat(note.getKnownIssues()).isEqualTo(KNOWN_ISSUES);
      assertThat(note.getUpgradeInstructions()).isEqualTo(UPGRADE_INSTRUCTIONS);
      assertThat(note.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(note.getCreatedAt()).isEqualTo(NOW);
      assertThat(note.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("状態はドラフト（DRAFT）で始まり、公開日時は未設定（null）になる（INF-AD-02 状態遷移の初期状態）")
    void shouldStartAsDraftWithoutPublishedAt() {
      ReleaseNote note = create(CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);

      assertThat(note.getStatus()).isEqualTo(ReleaseNoteStatus.DRAFT);
      assertThat(note.getPublishedAt()).isNull();
    }

    @Test
    @DisplayName("既知の問題・アップグレード手順を省略（null）しても作成できる（INF-AD-02 任意項目）")
    void shouldAllowMissingOptionalFields() {
      ReleaseNote note = create(CHANGES, null, null);

      assertThat(note.getKnownIssues()).isNull();
      assertThat(note.getUpgradeInstructions()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　\t"})
    @DisplayName("空白だけの既知の問題・アップグレード手順は未入力として null で保持する（空文字を保存しない）")
    void shouldNormalizeBlankOptionalFieldsToNull(String blank) {
      ReleaseNote note = create(CHANGES, blank, blank);

      assertThat(note.getKnownIssues()).isNull();
      assertThat(note.getUpgradeInstructions()).isNull();
    }

    @Test
    @DisplayName("変更内容・既知の問題・アップグレード手順が最大文字数ちょうどなら作成できる（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() {
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH);
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH);
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH);

      ReleaseNote note = create(changes, knownIssues, upgradeInstructions);

      assertThat(note.getChanges()).isEqualTo(changes);
      assertThat(note.getKnownIssues()).isEqualTo(knownIssues);
      assertThat(note.getUpgradeInstructions()).isEqualTo(upgradeInstructions);
    }
  }

  @Nested
  @DisplayName("入力の拒否（代替フロー3a・制約1・制約2）")
  class Reject {

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　\t"})
    @DisplayName("変更内容が空白だけのとき、IllegalArgumentExceptionとなる（UC 制約1 必須）")
    void shouldRejectBlankChanges(String blank) {
      assertThatThrownBy(() -> create(blank, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("変更内容が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（UC 制約2）")
    void shouldRejectTooLongChanges() {
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH + 1);

      assertThatThrownBy(() -> create(changes, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("既知の問題が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（ADR-002）")
    void shouldRejectTooLongKnownIssues() {
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH + 1);

      assertThatThrownBy(() -> create(CHANGES, knownIssues, UPGRADE_INSTRUCTIONS))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("アップグレード手順が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる（ADR-002）")
    void shouldRejectTooLongUpgradeInstructions() {
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH + 1);

      assertThatThrownBy(() -> create(CHANGES, KNOWN_ISSUES, upgradeInstructions))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
