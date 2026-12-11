package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackCategory;

/**
 * Reviewフィードバックの分類（UC-SR-008）の Flyway マイグレーションスクリプトのテスト。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK 制約と DEFAULT は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （BacklogItemMigrationMediumTest と同じ方針）。スクリプトのファイル名は固定せず、sprint_review_feedbacks に分類の列を
 * 追加するスクリプトを ag フォルダから探す。
 */
@Tag("small")
@DisplayName("Reviewフィードバックの分類のマイグレーションスクリプトのテスト（UC-SR-008）")
class ReviewFeedbackClassificationMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    Resource[] resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<String> candidates =
        Arrays.stream(resources)
            .map(ReviewFeedbackClassificationMigrationTest::normalized)
            .filter(
                body ->
                    body.contains("ALTER TABLE UNDECIDED_AG.SPRINT_REVIEW_FEEDBACKS")
                        && body.contains("ADD COLUMN CATEGORY"))
            .toList();
    assertThat(candidates)
        .as("sprint_review_feedbacks に category 列を追加するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    script = candidates.get(0);
  }

  private static String normalized(Resource resource) {
    try {
      return resource
          .getContentAsString(StandardCharsets.UTF_8)
          .replaceAll("\\s+", " ")
          .toUpperCase(Locale.ROOT);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  @DisplayName("分類の列は区分値の最大文字数（ReviewFeedback.CATEGORY_MAX_LENGTH）のVARCHARで追加する（ADR-002）")
  void shouldAddCategoryColumnWithMaxLength() {
    assertThat(script)
        .contains("ADD COLUMN CATEGORY VARCHAR(" + ReviewFeedback.CATEGORY_MAX_LENGTH + ")");
  }

  @Test
  @DisplayName("分類のCHECK制約はReviewFeedbackCategoryの7つのコード値をすべて許可する（制約1、ADR-003）")
  void shouldConstrainCategoryToEnumCodes() {
    assertThat(script).contains("CHECK (").contains("CATEGORY IN (");
    int start = script.indexOf("CATEGORY IN (") + "CATEGORY IN (".length();
    List<String> allowed =
        Arrays.stream(script.substring(start, script.indexOf(')', start)).split(","))
            .map(String::strip)
            .toList();
    // 許可する値はコード値だけで、日本語ラベルや定義にない値を含まない
    assertThat(allowed)
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(ReviewFeedbackCategory.values())
                .map(category -> "'" + category.name() + "'")
                .toList());
  }

  @Test
  @DisplayName("分類日時の列をTIMESTAMPで追加する")
  void shouldAddClassifiedAtColumn() {
    assertThat(script).contains("ADD COLUMN CLASSIFIED_AT TIMESTAMP");
  }

  @Test
  @DisplayName("楽観ロックのversion列を、既存の行も0で初期化するBIGINT NOT NULL DEFAULT 0で追加する（項目辞書の共通項目 version）")
  void shouldAddVersionColumnInitializedToZero() {
    assertThat(script).contains("ADD COLUMN VERSION BIGINT NOT NULL DEFAULT 0");
  }
}
