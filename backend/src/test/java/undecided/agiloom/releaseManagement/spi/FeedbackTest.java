package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック（INF-AD-07）の単体テスト（UC-AD-015）。
 *
 * <p>内容は必須・2000 文字以内（UC-AD-015 制約1・制約2）、利用者名は必須・255 文字以内（INF-AD-07 必須、
 * docs/plans/issue-788-plan.md F2）。分類・重要度（UC の「評価」、F3）は任意のカテゴリーのコード値で、空白だけなら未入力として
 * null にする（ADR-004、F5）。初期状態は新規（項目辞書が初期状態の正本、F4）。最大文字数は Feedback の定数を基準に組み立て、数値を
 * 直書きしない（ADR-002）。ただし UC 本文が明示する内容の上限（2000）だけは、定数がその値であることを直接確かめる。
 */
@Tag("small")
@DisplayName("フィードバックの単体テスト（UC-AD-015、INF-AD-07）")
class FeedbackTest {

  // ID 同士の取り違えを検出できるよう、別の値にする
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);

  private static final String USER_NAME = "山田 花子";
  private static final String CONTENT = "検索結果の並び順を保存できるようにしてほしい";
  private static final String CATEGORY = "FEATURE_REQUEST";
  private static final String IMPORTANCE = "HIGH";

  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  private static Feedback collect(
      String userName, String content, @Nullable String category, @Nullable String importance) {
    return Feedback.collect(
        FEEDBACK_ID, RELEASE_PLAN_ID, userName, content, category, importance, CREATED_AT);
  }

  private static Feedback collectWithCategory(@Nullable String category) {
    return collect(USER_NAME, CONTENT, category, IMPORTANCE);
  }

  private static Feedback collectWithImportance(@Nullable String importance) {
    return collect(USER_NAME, CONTENT, CATEGORY, importance);
  }

  @Nested
  @DisplayName("収集（基本フロー3〜5、状態）")
  class Collect {

    @Test
    @DisplayName("収集したとき、入力値・計画ID・作成日時を持ち、状態は新規（初期状態）、更新日時は作成日時になる")
    void shouldCollectAsNew() {
      Feedback feedback = collect(USER_NAME, CONTENT, CATEGORY, IMPORTANCE);

      assertThat(feedback.getId()).isEqualTo(FEEDBACK_ID);
      assertThat(feedback.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(feedback.getUserName()).isEqualTo(USER_NAME);
      assertThat(feedback.getContent()).isEqualTo(CONTENT);
      assertThat(feedback.getCategory()).isEqualTo(CATEGORY);
      assertThat(feedback.getImportance()).isEqualTo(IMPORTANCE);
      assertThat(feedback.getStatus()).isEqualTo(FeedbackStatus.NEW);
      assertThat(feedback.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(feedback.getUpdatedAt()).isEqualTo(CREATED_AT);
      assertThat(feedback.getVersion()).isNull();
    }

    @Test
    @DisplayName("分類・重要度が null のとき、未入力として null を持つ（分類・重要度は任意）")
    void shouldAcceptMissingCategoryAndImportance() {
      Feedback feedback = collect(USER_NAME, CONTENT, null, null);

      assertThat(feedback.getCategory()).isNull();
      assertThat(feedback.getImportance()).isNull();
      assertThat(feedback.getStatus()).isEqualTo(FeedbackStatus.NEW);
    }

    @Test
    @DisplayName("分類・重要度が空文字・空白だけのとき、未入力として null を持つ（空文字をそのまま保存しない、F5）")
    void shouldTreatBlankCategoryAndImportanceAsMissing() {
      assertThat(collectWithCategory("").getCategory()).isNull();
      assertThat(collectWithCategory("   ").getCategory()).isNull();
      assertThat(collectWithImportance("").getImportance()).isNull();
      assertThat(collectWithImportance("   ").getImportance()).isNull();
    }
  }

  @Nested
  @DisplayName("必須項目（UC-AD-015 制約1・代替フロー3a、INF-AD-07 必須）")
  class Required {

    @Test
    @DisplayName("内容が空文字・空白だけのとき、IllegalArgumentExceptionとなる（制約1）")
    void shouldRejectBlankContent() {
      assertThatThrownBy(() -> collect(USER_NAME, "", null, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> collect(USER_NAME, "   ", null, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("利用者名が空文字・空白だけのとき、IllegalArgumentExceptionとなる（INF-AD-07 必須、F2）")
    void shouldRejectBlankUserName() {
      assertThatThrownBy(() -> collect("", CONTENT, null, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> collect("   ", CONTENT, null, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("分類・重要度以外の引数が null のとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      assertThatThrownBy(
              () ->
                  Feedback.collect(
                      null, RELEASE_PLAN_ID, USER_NAME, CONTENT, null, null, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> Feedback.collect(FEEDBACK_ID, null, USER_NAME, CONTENT, null, null, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> collect(null, CONTENT, null, null))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> collect(USER_NAME, null, null, null))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  Feedback.collect(
                      FEEDBACK_ID, RELEASE_PLAN_ID, USER_NAME, CONTENT, null, null, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("最大文字数（UC-AD-015 制約2、ADR-002）")
  class MaxLength {

    @Test
    @DisplayName("内容の上限は UC-AD-015 制約2 の2000文字である")
    void contentMaxLengthShouldBe2000() {
      assertThat(Feedback.CONTENT_MAX_LENGTH).isEqualTo(2000);
    }

    @Test
    @DisplayName("内容が2000文字ちょうどなら収集でき、2001文字ならIllegalArgumentExceptionとなる（制約2）")
    void shouldBoundContent() {
      String max = "あ".repeat(Feedback.CONTENT_MAX_LENGTH);
      String over = "あ".repeat(Feedback.CONTENT_MAX_LENGTH + 1);

      assertThat(collect(USER_NAME, max, null, null).getContent()).isEqualTo(max);
      assertThatThrownBy(() -> collect(USER_NAME, over, null, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("利用者名が最大文字数ちょうどなら収集でき、1文字超えるとIllegalArgumentExceptionとなる（F2）")
    void shouldBoundUserName() {
      String max = "い".repeat(Feedback.USER_NAME_MAX_LENGTH);

      assertThat(collect(max, CONTENT, null, null).getUserName()).isEqualTo(max);
      assertThatThrownBy(() -> collect(max + "い", CONTENT, null, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("分類・重要度が最大文字数ちょうどなら収集でき、1文字超えるとIllegalArgumentExceptionとなる（F5）")
    void shouldBoundCategoryAndImportance() {
      String category = "A".repeat(Feedback.CATEGORY_MAX_LENGTH);
      String importance = "B".repeat(Feedback.IMPORTANCE_MAX_LENGTH);

      Feedback atMax = collect(USER_NAME, CONTENT, category, importance);
      assertThat(atMax.getCategory()).isEqualTo(category);
      assertThat(atMax.getImportance()).isEqualTo(importance);

      assertThatThrownBy(() -> collectWithCategory(category + "A"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> collectWithImportance(importance + "B"))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("分類・重要度のコード値の形式（ADR-004 カテゴリー、F5）")
  class CategoryCode {

    @Test
    @DisplayName("英大文字とアンダースコアだけのコード値なら収集できる")
    void shouldAcceptUppercaseCodes() {
      assertThat(collectWithCategory("BUG").getCategory()).isEqualTo("BUG");
      assertThat(collectWithImportance("LOW").getImportance()).isEqualTo("LOW");
    }

    @Test
    @DisplayName("分類に小文字・日本語・数字・ハイフンを含むとき、IllegalArgumentExceptionとなる")
    void shouldRejectInvalidCategoryCodes() {
      assertThatThrownBy(() -> collectWithCategory("feature_request"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> collectWithCategory("新機能要望"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> collectWithCategory("BUG1"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> collectWithCategory("FEATURE-REQUEST"))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("重要度に小文字・日本語を含むとき、IllegalArgumentExceptionとなる")
    void shouldRejectInvalidImportanceCodes() {
      assertThatThrownBy(() -> collectWithImportance("high"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> collectWithImportance("高"))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
