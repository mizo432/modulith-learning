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
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;

/**
 * 既存Storyの変更記録（UC-SR-011）の Flyway マイグレーションスクリプトのテスト。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK 制約・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReviewFeedbackDispositionMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、sprint_review_story_changes を
 * 作成するスクリプトを ag フォルダから探す。
 */
@Tag("small")
@DisplayName("既存Storyの変更記録のマイグレーションスクリプトのテスト（UC-SR-011）")
class ExistingStoryChangeMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE = "CREATE TABLE UNDECIDED_AG.SPRINT_REVIEW_STORY_CHANGES";

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** 変更記録のテーブルを作成するスクリプト。 */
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
        .as("sprint_review_story_changes を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  /** CREATE TABLE 文の本体（開き括弧から閉じ括弧まで）を返す。 */
  private String table() {
    int start = script.indexOf(CREATE_TABLE);
    return script.substring(start, script.indexOf(");", start));
  }

  /** CREATE TABLE 文のうち、指定した列の定義（列名の後ろから次のカンマまで）を返す。 */
  private String column(String name) {
    Matcher matcher = Pattern.compile("(?<![A-Z_])" + name + " ([^,]*)").matcher(table());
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
  @DisplayName("変更記録のスクリプトのバージョンは、ag フォルダの既存のスクリプトと重複しない（日時ベースのバージョン）")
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
  @DisplayName("主キーのIDと、根拠のフィードバックIDをBIGINT NOT NULLで持つ（基本フロー5 変更理由としてフィードバックを紐付ける）")
  void shouldDefineIdAndFeedbackId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("FEEDBACK_ID")).isEqualTo("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("フィードバックIDは同じスキーマのsprint_review_feedbacksを参照する（モジュール内に閉じたFK）")
  void shouldReferenceFeedbackInSameSchema() {
    assertThat(script)
        .contains("FOREIGN KEY (FEEDBACK_ID) REFERENCES UNDECIDED_AG.SPRINT_REVIEW_FEEDBACKS (ID)");
  }

  @Test
  @DisplayName("FKはundecided_agスキーマの表だけを参照し、他モジュールの表（backlog_itemsなど）を参照しない（対象項目はIDだけで持つ）")
  void shouldReferenceOnlySprintReviewFeedbacks() {
    Matcher matcher = Pattern.compile("REFERENCES ([A-Z_.]+)").matcher(script);
    List<String> referenced = matcher.results().map(result -> result.group(1)).toList();

    assertThat(referenced).containsExactly("UNDECIDED_AG.SPRINT_REVIEW_FEEDBACKS");
  }

  @Test
  @DisplayName("対象項目の種別は区分値の最大文字数（ReviewFeedback.RELATED_ITEM_TYPE_MAX_LENGTH）のVARCHAR NOT NULL、対象項目IDはBIGINT NOT NULLで持つ（ADR-002）")
  void shouldDefineItemColumns() {
    assertThat(column("ITEM_TYPE"))
        .isEqualTo("VARCHAR(" + ReviewFeedback.RELATED_ITEM_TYPE_MAX_LENGTH + ") NOT NULL");
    assertThat(column("ITEM_ID")).isEqualTo("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("対象項目の種別のCHECK制約はReviewFeedbackRelatedItemTypeのコード値（STORY・FEATURE・EPIC）だけを許可する（ADR-003）")
  void shouldConstrainItemTypeToEnumCodes() {
    assertThat(script).contains("ITEM_TYPE IN (");
    int start = script.indexOf("ITEM_TYPE IN (") + "ITEM_TYPE IN (".length();
    List<String> allowed =
        Arrays.stream(script.substring(start, script.indexOf(')', start)).split(","))
            .map(String::strip)
            .toList();
    assertThat(allowed)
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(ReviewFeedbackRelatedItemType.values())
                .map(type -> "'" + type.name() + "'")
                .toList());
  }

  @Test
  @DisplayName("変更内容は上限を設けないTEXT NOT NULLで持つ（項目辞書 本文系はTEXT、基本フロー4）")
  void shouldDefineChangeContentAsRequiredText() {
    assertThat(column("CHANGE_CONTENT")).isEqualTo("TEXT NOT NULL");
  }

  @Test
  @DisplayName("変更者はBIGINT NOT NULL、変更日時はTIMESTAMP NOT NULLで持つ（制約2 変更履歴）")
  void shouldDefineChangedByAndChangedAt() {
    assertThat(column("CHANGED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column("CHANGED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ（項目辞書の共通項目 version）")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }

  @Test
  @DisplayName("一意制約を張らず、同じフィードバック・同じ対象項目への変更を履歴として複数行持てる（制約2 変更履歴、代替フロー3a）")
  void shouldNotConstrainUniqueness() {
    assertThat(script).doesNotContain("UNIQUE");
  }
}
