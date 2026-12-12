package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;

/**
 * フィードバック対応方針（UC-SR-009、INF-SR-06）の Flyway マイグレーションスクリプトのテスト。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK 制約・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReviewFeedbackClassificationMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、
 * sprint_review_feedback_dispositions を作成するスクリプトを ag フォルダから探す。
 */
@Tag("small")
@DisplayName("フィードバック対応方針のマイグレーションスクリプトのテスト（UC-SR-009）")
class ReviewFeedbackDispositionMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE =
      "CREATE TABLE UNDECIDED_AG.SPRINT_REVIEW_FEEDBACK_DISPOSITIONS";

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** 対応方針のテーブルを作成するスクリプト。 */
  private Resource scriptResource;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> normalized(resource).contains(CREATE_TABLE))
            .toList();
    assertThat(candidates)
        .as("sprint_review_feedback_dispositions を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  /** CREATE TABLE 文のうち、指定した列の定義（列名の後ろから次のカンマまで）を返す。 */
  private String column(String name) {
    int start = script.indexOf(CREATE_TABLE);
    String table = script.substring(start, script.indexOf(");", start));
    Matcher matcher = Pattern.compile("(?<![A-Z_])" + name + " ([^,]*)").matcher(table);
    assertThat(matcher.find()).as("列 %s の定義がある", name).isTrue();
    return matcher.group(1).strip();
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
  @DisplayName("対応方針のスクリプトのバージョンは、ag フォルダの既存のスクリプトと重複しない（日時ベースのバージョン）")
  void migrationVersionShouldNotDuplicateExisting() {
    String version = version(scriptResource);

    assertThat(version).matches("V\\d{14}");
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> version(resource).equals(version))
                .map(Resource::getFilename)
                .toList())
        .containsExactly(scriptResource.getFilename());
  }

  @Test
  @DisplayName("主キーのIDと、フィードバックIDをBIGINT NOT NULLで持つ（INF-SR-06 #1・#2）")
  void shouldDefineIdAndFeedbackId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("FEEDBACK_ID")).isEqualTo("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("フィードバックIDに一意制約uk_sprint_review_feedback_dispositions_feedbackを張る（INF-SR-06 単一性、フィードバックごとに1件）")
  void shouldConstrainFeedbackIdUnique() {
    assertThat(script)
        .contains("CONSTRAINT UK_SPRINT_REVIEW_FEEDBACK_DISPOSITIONS_FEEDBACK UNIQUE (FEEDBACK_ID)");
  }

  @Test
  @DisplayName("フィードバックIDは同じスキーマのsprint_review_feedbacksを参照する（モジュール内に閉じたFK）")
  void shouldReferenceFeedbackInSameSchema() {
    assertThat(script)
        .contains("FOREIGN KEY (FEEDBACK_ID) REFERENCES UNDECIDED_AG.SPRINT_REVIEW_FEEDBACKS (ID)");
  }

  @Test
  @DisplayName("対応方針の列は区分値の最大文字数（ReviewFeedbackDisposition.DISPOSITION_MAX_LENGTH）のVARCHAR NOT NULLで持つ（ADR-002）")
  void shouldDefineDispositionColumnWithMaxLength() {
    assertThat(column("DISPOSITION"))
        .isEqualTo("VARCHAR(" + ReviewFeedbackDisposition.DISPOSITION_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("対応方針のCHECK制約はReviewFeedbackDispositionTypeの6つのコード値だけを許可する（INF-SR-13、ADR-003）")
  void shouldConstrainDispositionToEnumCodes() {
    assertThat(script).contains("DISPOSITION IN (");
    int start = script.indexOf("DISPOSITION IN (") + "DISPOSITION IN (".length();
    List<String> allowed =
        Arrays.stream(script.substring(start, script.indexOf(')', start)).split(","))
            .map(String::strip)
            .toList();
    // 許可する値はコード値だけで、日本語ラベルや EVT-SR-009 の「対応/延期/見送り」を含まない
    assertThat(allowed)
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(ReviewFeedbackDispositionType.values())
                .map(type -> "'" + type.name() + "'")
                .toList());
  }

  @Test
  @DisplayName("判断理由は上限を設けないTEXT NOT NULLで持つ（INF-SR-06 #4 必須、UC-SR-009 制約2）")
  void shouldDefineReasonAsRequiredText() {
    assertThat(column("REASON")).isEqualTo("TEXT NOT NULL");
  }

  @Test
  @DisplayName("確認対象者は最大文字数（CONFIRMATION_TARGET_MAX_LENGTH）のVARCHAR、確認事項はTEXTで、どちらもNULLを許す（代替フロー6b、NEED_INFOのときだけ記録）")
  void shouldDefineConfirmationColumnsAsNullable() {
    assertThat(column("CONFIRMATION_TARGET"))
        .startsWith("VARCHAR(" + ReviewFeedbackDisposition.CONFIRMATION_TARGET_MAX_LENGTH + ")")
        .doesNotContain("NOT NULL");
    assertThat(column("CONFIRMATION_ITEMS")).startsWith("TEXT").doesNotContain("NOT NULL");
  }

  @Test
  @DisplayName("判断者はBIGINT NOT NULL、作成日時はTIMESTAMP NOT NULL、更新日時はNULLを許すTIMESTAMPで持つ（INF-SR-06 #5〜#7）")
  void shouldDefineDecidedByAndTimestamps() {
    assertThat(column("DECIDED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("UPDATED_AT")).startsWith("TIMESTAMP").doesNotContain("NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ（項目辞書の共通項目 version）")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }
}
