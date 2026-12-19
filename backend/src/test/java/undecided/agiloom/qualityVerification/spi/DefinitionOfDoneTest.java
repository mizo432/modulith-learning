package undecided.agiloom.qualityVerification.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done（INF-QL-01）の単体テスト（UC-QL-001 Definition of Doneを定義する、UC-QL-002 Definition of Doneを更新する）。
 *
 * <p>完成基準の項目は 1 件以上必須（UC 制約1、代替フロー3a）、各項目は {@link DefinitionOfDone#CRITERION_MAX_LENGTH} 文字以内（UC 制約2）、
 * タイトルは必須で {@link DefinitionOfDone#TITLE_MAX_LENGTH} 文字以内（INF-QL-01 属性一覧、docs/plans/issue-1033-plan.md M7）。
 * 作成日時・更新日時はマイクロ秒に切り捨てる（spec1033-task.md、#1287）。桁数は定数から組み立て、数値を直書きしない（ADR-002）。
 *
 * <p>項目の検証を項目の生成と集約の定義のどちらで行っても拒否を観測できるよう、拒否のテストでは項目の生成も例外を確かめるラムダの中で
 * 行う。
 */
@Tag("small")
@DisplayName("Definition of Doneの単体テスト（UC-QL-001・UC-QL-002、INF-QL-01）")
class DefinitionOfDoneTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId DOD_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final String TITLE = "チームAの完成の定義";
  private static final LocalDateTime CREATED_AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 19, 10, 30, 15, 123_456_789);
  private static final LocalDateTime CREATED_AT_TRUNCATED =
      LocalDateTime.of(2026, 12, 19, 10, 30, 15, 123_456_000);

  private static long nextCriterionId = 9201L;

  private static DefinitionOfDoneCriterion criterion(String content) {
    return DefinitionOfDoneCriterion.define(SnowflakeId.of(nextCriterionId++), content);
  }

  private static List<DefinitionOfDoneCriterion> criteria(String... contents) {
    return Arrays.stream(contents).map(DefinitionOfDoneTest::criterion).toList();
  }

  private static DefinitionOfDone define(String title, List<DefinitionOfDoneCriterion> criteria) {
    return DefinitionOfDone.define(
        DOD_ID, SCRUM_TEAM_ID, title, criteria, CREATED_BY, CREATED_AT_WITH_NANOS);
  }

  private static DefinitionOfDone define(String... contents) {
    return define(TITLE, criteria(contents));
  }

  @Nested
  @DisplayName("定義できる場合（基本フロー3〜5）")
  class Define {

    @Test
    @DisplayName("ID・スクラムチームID・タイトル・定義者を持ち、完成基準の項目を入力の順に、表示順0から連番で持つ")
    void shouldHoldDefinedValuesInInputOrder() {
      DefinitionOfDone dod = define("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");

      assertThat(dod.getId()).isEqualTo(DOD_ID);
      assertThat(dod.getScrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
      assertThat(dod.getTitle()).isEqualTo(TITLE);
      assertThat(dod.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getContent)
          .containsExactly("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");
      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getDisplayOrder)
          .containsExactly(0, 1, 2);
    }

    @Test
    @DisplayName("作成日時と更新日時は、定義日時をマイクロ秒に切り捨てた同じ値になる（#1287）")
    void shouldTruncateCreatedAtToMicros() {
      DefinitionOfDone dod = define("コードレビュー済み");

      assertThat(dod.getCreatedAt()).isEqualTo(CREATED_AT_TRUNCATED);
      assertThat(dod.getUpdatedAt()).isEqualTo(CREATED_AT_TRUNCATED);
    }

    @Test
    @DisplayName("新規の定義では楽観ロックのバージョンはnull（保存時に設定される）")
    void shouldHaveNoVersionBeforeSave() {
      assertThat(define("コードレビュー済み").getVersion()).isNull();
    }

    @Test
    @DisplayName("完成基準の項目は外から変更できない")
    void shouldExposeUnmodifiableCriteria() {
      DefinitionOfDone dod = define("コードレビュー済み");

      assertThatThrownBy(() -> dod.getCriteria().add(criterion("追加")))
          .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("項目1件だけでも定義できる（必須は1件以上）")
    void shouldAcceptSingleCriterion() {
      assertThat(define("コードレビュー済み").getCriteria()).hasSize(1);
    }

    @Test
    @DisplayName("項目・タイトルが最大文字数ちょうどのとき定義でき、値は切り詰められない（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() {
      String content = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH);
      String title = "い".repeat(DefinitionOfDone.TITLE_MAX_LENGTH);

      DefinitionOfDone dod = define(title, criteria(content));

      assertThat(dod.getTitle()).isEqualTo(title);
      assertThat(dod.getCriteria().get(0).getContent()).isEqualTo(content);
    }

    @Test
    @DisplayName("前後に空白がある項目は空白を保持したまま定義でき、同じ内容の項目も拒否しない（D3）")
    void shouldKeepSurroundingSpacesAndAllowDuplicates() {
      DefinitionOfDone dod = define(" コードレビュー済み ", "テスト合格", "テスト合格");

      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getContent)
          .containsExactly(" コードレビュー済み ", "テスト合格", "テスト合格");
    }
  }

  @Nested
  @DisplayName("完成基準の項目が必須・500文字以内でないとき、IllegalArgumentExceptionとなる（UC 制約1・2、代替フロー3a）")
  class CriteriaRules {

    @Test
    @DisplayName("項目が0件のとき拒否する")
    void shouldRejectEmptyCriteria() {
      assertThatThrownBy(() -> define(TITLE, new ArrayList<>()))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("空文字の項目を含むとき拒否する")
    void shouldRejectEmptyCriterion() {
      assertThatThrownBy(() -> define("コードレビュー済み", ""))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("空白だけの項目を含むとき拒否する（空白だけは未入力として扱う）")
    void shouldRejectBlankCriterion() {
      assertThatThrownBy(() -> define("コードレビュー済み", " 　 "))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("項目が最大文字数（CRITERION_MAX_LENGTH）を1文字超えるとき拒否する")
    void shouldRejectTooLongCriterion() {
      assertThatThrownBy(
              () -> define("コードレビュー済み", "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1)))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("完成基準の項目を更新する（UC-QL-002 基本フロー4・6、docs/plans/issue-1034-plan.md D3・D4）")
  class UpdateCriteria {

    private static final LocalDateTime UPDATED_AT_WITH_NANOS =
        LocalDateTime.of(2026, 12, 20, 15, 45, 30, 987_654_321);
    private static final LocalDateTime UPDATED_AT_TRUNCATED =
        LocalDateTime.of(2026, 12, 20, 15, 45, 30, 987_654_000);

    @Test
    @DisplayName("更新したとき、完成基準の項目は入力の項目だけになり、入力の順に表示順0から連番で並ぶ（旧項目は残らない）")
    void shouldReplaceCriteriaInInputOrder() {
      DefinitionOfDone dod = define("コードレビュー済み", "単体テスト合格", "ドキュメント更新済み");

      dod.updateCriteria(criteria("結合テスト合格", "コードレビュー済み"), UPDATED_AT_WITH_NANOS);

      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getContent)
          .containsExactly("結合テスト合格", "コードレビュー済み");
      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getDisplayOrder)
          .containsExactly(0, 1);
    }

    @Test
    @DisplayName("更新日時は、更新日時をマイクロ秒に切り捨てた値になる（#1287）")
    void shouldTruncateUpdatedAtToMicros() {
      DefinitionOfDone dod = define("コードレビュー済み");

      dod.updateCriteria(criteria("単体テスト合格"), UPDATED_AT_WITH_NANOS);

      assertThat(dod.getUpdatedAt()).isEqualTo(UPDATED_AT_TRUNCATED);
    }

    @Test
    @DisplayName("更新しても、ID・スクラムチームID・タイトル・定義者・定義日時は変わらない（タイトルは UC の修正対象ではない、D4）")
    void shouldKeepDefinitionValues() {
      DefinitionOfDone dod = define("コードレビュー済み");

      dod.updateCriteria(criteria("単体テスト合格"), UPDATED_AT_WITH_NANOS);

      assertThat(dod.getId()).isEqualTo(DOD_ID);
      assertThat(dod.getScrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
      assertThat(dod.getTitle()).isEqualTo(TITLE);
      assertThat(dod.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(dod.getCreatedAt()).isEqualTo(CREATED_AT_TRUNCATED);
    }

    @Test
    @DisplayName("更新前と同じ内容の項目でも更新でき、更新日時は新しい値になる（D8）")
    void shouldAcceptSameContents() {
      DefinitionOfDone dod = define("コードレビュー済み", "単体テスト合格");

      dod.updateCriteria(criteria("コードレビュー済み", "単体テスト合格"), UPDATED_AT_WITH_NANOS);

      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getContent)
          .containsExactly("コードレビュー済み", "単体テスト合格");
      assertThat(dod.getUpdatedAt()).isEqualTo(UPDATED_AT_TRUNCATED);
    }

    @Test
    @DisplayName("項目が最大文字数ちょうどのとき更新でき、値は切り詰められない（UC-QL-002 制約2、ADR-002）")
    void shouldAcceptMaxLength() {
      DefinitionOfDone dod = define("コードレビュー済み");
      String content = "あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH);

      dod.updateCriteria(criteria(content), UPDATED_AT_WITH_NANOS);

      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getContent)
          .containsExactly(content);
    }

    @Test
    @DisplayName("更新後も完成基準の項目は外から変更できない")
    void shouldExposeUnmodifiableCriteriaAfterUpdate() {
      DefinitionOfDone dod = define("コードレビュー済み");

      dod.updateCriteria(criteria("単体テスト合格"), UPDATED_AT_WITH_NANOS);

      assertThatThrownBy(() -> dod.getCriteria().add(criterion("追加")))
          .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("項目が0件のとき、IllegalArgumentExceptionとなり、項目と更新日時は更新前のまま（UC-QL-002 制約1、代替フロー4a）")
    void shouldRejectEmptyCriteriaWithoutChange() {
      DefinitionOfDone dod = define("コードレビュー済み", "単体テスト合格");

      assertThatThrownBy(() -> dod.updateCriteria(new ArrayList<>(), UPDATED_AT_WITH_NANOS))
          .isInstanceOf(IllegalArgumentException.class);
      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getContent)
          .containsExactly("コードレビュー済み", "単体テスト合格");
      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getDisplayOrder)
          .containsExactly(0, 1);
      assertThat(dod.getUpdatedAt()).isEqualTo(CREATED_AT_TRUNCATED);
    }

    @Test
    @DisplayName("空白だけの項目・最大文字数を1文字超える項目は、項目の生成時にIllegalArgumentExceptionとなり、DoDは更新前のまま（UC-QL-002 制約1・2）")
    void shouldRejectInvalidCriterionWithoutChange() {
      DefinitionOfDone dod = define("コードレビュー済み");

      assertThatThrownBy(
              () -> dod.updateCriteria(criteria("単体テスト合格", "  "), UPDATED_AT_WITH_NANOS))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () ->
                  dod.updateCriteria(
                      criteria("あ".repeat(DefinitionOfDone.CRITERION_MAX_LENGTH + 1)),
                      UPDATED_AT_WITH_NANOS))
          .isInstanceOf(IllegalArgumentException.class);
      assertThat(dod.getCriteria())
          .extracting(DefinitionOfDoneCriterion::getContent)
          .containsExactly("コードレビュー済み");
      assertThat(dod.getUpdatedAt()).isEqualTo(CREATED_AT_TRUNCATED);
    }
  }

  @Nested
  @DisplayName("タイトルが必須・最大文字数以内でないとき、IllegalArgumentExceptionとなる（INF-QL-01 title 必須、M7）")
  class TitleRules {

    @Test
    @DisplayName("タイトルが空文字のとき拒否する")
    void shouldRejectEmptyTitle() {
      assertThatThrownBy(() -> define("", criteria("コードレビュー済み")))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("タイトルが空白だけのとき拒否する")
    void shouldRejectBlankTitle() {
      assertThatThrownBy(() -> define("  ", criteria("コードレビュー済み")))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("タイトルが最大文字数（TITLE_MAX_LENGTH）を1文字超えるとき拒否する")
    void shouldRejectTooLongTitle() {
      assertThatThrownBy(
              () ->
                  define(
                      "い".repeat(DefinitionOfDone.TITLE_MAX_LENGTH + 1),
                      criteria("コードレビュー済み")))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
