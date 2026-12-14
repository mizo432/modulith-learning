package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート（INF-AD-02）の更新の単体テスト（UC-AD-005）。
 *
 * <p>最大文字数は ReleaseNote の定数を基準に組み立て、数値を直書きしない（ADR-002）。文字数は全角文字で数え、バイト数で数える誤りを
 * 検出する。拒否した場合に一部の項目だけが書き換わる誤りを検出するため、拒否の後に元の値が残ることを確かめる。
 */
@Tag("small")
@DisplayName("リリースノート（INF-AD-02）の更新の単体テスト（UC-AD-005）")
class ReleaseNoteUpdateTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId ID = SnowflakeId.of(9101L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);

  private static final String OLD_CHANGES = "ログイン画面の表示速度を改善した";
  private static final String OLD_KNOWN_ISSUES = "Safari 16 で一覧の並び順が崩れることがある";
  private static final String OLD_UPGRADE_INSTRUCTIONS = "キャッシュを削除してから再ログインする";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);

  private static final String NEW_CHANGES = "検索結果の件数表示を修正した";
  private static final String NEW_KNOWN_ISSUES = "大量データの CSV 出力に時間がかかる";
  private static final String NEW_UPGRADE_INSTRUCTIONS = "設定ファイルの search.limit を見直す";
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 15, 11, 30);

  private static ReleaseNote draftNote() {
    return ReleaseNote.create(
        ID,
        RELEASE_PLAN_ID,
        OLD_CHANGES,
        OLD_KNOWN_ISSUES,
        OLD_UPGRADE_INSTRUCTIONS,
        CREATED_BY,
        CREATED_AT);
  }

  /** 公開済みのノート。公開の操作は UC-AD-005 の範囲外のため、同じパッケージから状態を直接設定する。 */
  private static ReleaseNote publishedNote() {
    ReleaseNote note = draftNote();
    note.status = ReleaseNoteStatus.PUBLISHED;
    note.publishedAt = CREATED_AT.plusHours(1);
    return note;
  }

  private static void assertUnchanged(ReleaseNote note) {
    assertThat(note.getChanges()).isEqualTo(OLD_CHANGES);
    assertThat(note.getKnownIssues()).isEqualTo(OLD_KNOWN_ISSUES);
    assertThat(note.getUpgradeInstructions()).isEqualTo(OLD_UPGRADE_INSTRUCTIONS);
    assertThat(note.getUpdatedAt()).isEqualTo(CREATED_AT);
  }

  @Nested
  @DisplayName("更新する（基本フロー4〜6）")
  class Update {

    @Test
    @DisplayName("変更内容・既知の問題・アップグレード手順を新しい値にし、更新日時を記録する")
    void shouldReplaceEditableFields() {
      ReleaseNote note = draftNote();

      note.update(NEW_CHANGES, NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS, UPDATED_AT);

      assertThat(note.getChanges()).isEqualTo(NEW_CHANGES);
      assertThat(note.getKnownIssues()).isEqualTo(NEW_KNOWN_ISSUES);
      assertThat(note.getUpgradeInstructions()).isEqualTo(NEW_UPGRADE_INSTRUCTIONS);
      assertThat(note.getUpdatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    @DisplayName("ID・計画ID・作成者・作成日時・状態（ドラフト）・公開日時（未設定）は変わらない（更新できる項目は3つだけ）")
    void shouldKeepNonEditableFields() {
      ReleaseNote note = draftNote();

      note.update(NEW_CHANGES, NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS, UPDATED_AT);

      assertThat(note.getId()).isEqualTo(ID);
      assertThat(note.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(note.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(note.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(note.getStatus()).isEqualTo(ReleaseNoteStatus.DRAFT);
      assertThat(note.getPublishedAt()).isNull();
    }

    @Test
    @DisplayName("既知の問題・アップグレード手順を省略（null）したとき、既存の値は消えて null になる（任意項目、全置換）")
    void shouldClearOptionalFieldsWhenNull() {
      ReleaseNote note = draftNote();

      note.update(NEW_CHANGES, null, null, UPDATED_AT);

      assertThat(note.getKnownIssues()).isNull();
      assertThat(note.getUpgradeInstructions()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　\t"})
    @DisplayName("空白だけの既知の問題・アップグレード手順は未入力として null にする（空文字を保存しない）")
    void shouldNormalizeBlankOptionalFieldsToNull(String blank) {
      ReleaseNote note = draftNote();

      note.update(NEW_CHANGES, blank, blank, UPDATED_AT);

      assertThat(note.getKnownIssues()).isNull();
      assertThat(note.getUpgradeInstructions()).isNull();
    }

    @Test
    @DisplayName("変更内容・既知の問題・アップグレード手順が最大文字数ちょうどなら更新できる（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() {
      ReleaseNote note = draftNote();
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH);
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH);
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH);

      note.update(changes, knownIssues, upgradeInstructions, UPDATED_AT);

      assertThat(note.getChanges()).isEqualTo(changes);
      assertThat(note.getKnownIssues()).isEqualTo(knownIssues);
      assertThat(note.getUpgradeInstructions()).isEqualTo(upgradeInstructions);
    }
  }

  @Nested
  @DisplayName("入力の拒否（代替フロー4a・制約1・制約2）")
  class Reject {

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "　\t"})
    @DisplayName("変更内容が空白だけのとき、IllegalArgumentExceptionとなり、どの項目も更新日時も変わらない（UC 制約1 必須）")
    void shouldRejectBlankChanges(String blank) {
      ReleaseNote note = draftNote();

      assertThatThrownBy(
              () -> note.update(blank, NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(note);
    }

    @Test
    @DisplayName("変更内容が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなり、どの項目も変わらない（UC 制約2）")
    void shouldRejectTooLongChanges() {
      ReleaseNote note = draftNote();
      String changes = "あ".repeat(ReleaseNote.CHANGES_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> note.update(changes, NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(note);
    }

    @Test
    @DisplayName("既知の問題が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなり、先に検証を通った変更内容も変わらない")
    void shouldRejectTooLongKnownIssues() {
      ReleaseNote note = draftNote();
      String knownIssues = "い".repeat(ReleaseNote.KNOWN_ISSUES_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> note.update(NEW_CHANGES, knownIssues, NEW_UPGRADE_INSTRUCTIONS, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(note);
    }

    @Test
    @DisplayName("アップグレード手順が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなり、変更内容・既知の問題も変わらない")
    void shouldRejectTooLongUpgradeInstructions() {
      ReleaseNote note = draftNote();
      String upgradeInstructions = "う".repeat(ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> note.update(NEW_CHANGES, NEW_KNOWN_ISSUES, upgradeInstructions, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(note);
    }
  }

  @Nested
  @DisplayName("終端状態（公開）は完全に不変（409）")
  class Terminal {

    @Test
    @DisplayName("公開済みのノートを更新したとき、IllegalStateExceptionとなり、項目・更新日時・状態・公開日時は変わらない")
    void shouldRejectUpdateOfPublishedNote() {
      ReleaseNote note = publishedNote();

      assertThatThrownBy(
              () ->
                  note.update(NEW_CHANGES, NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS, UPDATED_AT))
          .isInstanceOf(IllegalStateException.class);
      assertUnchanged(note);
      assertThat(note.getStatus()).isEqualTo(ReleaseNoteStatus.PUBLISHED);
      assertThat(note.getPublishedAt()).isEqualTo(CREATED_AT.plusHours(1));
    }
  }
}
