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
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;

/**
 * バックログ候補（UC-SR-010、INF-SR-07）の Flyway マイグレーションスクリプトのテスト。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK 制約・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReviewFeedbackDispositionMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、
 * sprint_review_backlog_candidates を作成するスクリプトを ag フォルダから探す。
 */
@Tag("small")
@DisplayName("バックログ候補のマイグレーションスクリプトのテスト（UC-SR-010）")
class BacklogCandidateMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE =
      "CREATE TABLE UNDECIDED_AG.SPRINT_REVIEW_BACKLOG_CANDIDATES";

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** バックログ候補のテーブルを作成するスクリプト。 */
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
        .as("sprint_review_backlog_candidates を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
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
  @DisplayName("バックログ候補のスクリプトのバージョンは、ag フォルダの既存のスクリプトと重複しない（日時ベースのバージョン）")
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
  @DisplayName("主キーのIDと、元のフィードバックIDをBIGINT NOT NULLで持つ（INF-SR-07 #1・#2、UC-SR-010 制約1）")
  void shouldDefineIdAndFeedbackId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("FEEDBACK_ID")).isEqualTo("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("元のフィードバックIDは同じスキーマのsprint_review_feedbacksを参照する（モジュール内に閉じたFK）")
  void shouldReferenceFeedbackInSameSchema() {
    assertThat(script)
        .contains("FOREIGN KEY (FEEDBACK_ID) REFERENCES UNDECIDED_AG.SPRINT_REVIEW_FEEDBACKS (ID)");
  }

  @Test
  @DisplayName("FKは同じスキーマのsprint_review_feedbacksだけを参照し、requirementBacklogのbacklog_itemsなど他の表は参照しない（計画R1）")
  void shouldReferenceOnlyFeedbackTable() {
    Matcher matcher = Pattern.compile("REFERENCES ([A-Z_.]+)").matcher(script);
    List<String> referenced = matcher.results().map(result -> result.group(1)).toList();

    assertThat(referenced).containsOnly("UNDECIDED_AG.SPRINT_REVIEW_FEEDBACKS");
  }

  @Test
  @DisplayName("元のフィードバックIDに一意制約を張らない（INF-SR-07 フィードバックとは多対1、計画R6）")
  void shouldNotConstrainFeedbackIdUnique() {
    assertThat(script).doesNotContainPattern("UNIQUE \\(\\s*FEEDBACK_ID\\s*\\)");
    assertThat(column("FEEDBACK_ID")).doesNotContain("UNIQUE");
  }

  @Test
  @DisplayName("種類の列は区分値の最大文字数（BacklogCandidate.TYPE_MAX_LENGTH）のVARCHAR NOT NULLで持つ（ADR-002）")
  void shouldDefineTypeColumnWithMaxLength() {
    assertThat(column("TYPE"))
        .isEqualTo("VARCHAR(" + BacklogCandidate.TYPE_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("種類のCHECK制約はBacklogCandidateTypeの3つのコード値だけを許可する（INF-SR-07 #3、ADR-003）")
  void shouldConstrainTypeToEnumCodes() {
    assertThat(script).contains("TYPE IN (");
    int start = script.indexOf("TYPE IN (") + "TYPE IN (".length();
    List<String> allowed =
        Arrays.stream(script.substring(start, script.indexOf(')', start)).split(","))
            .map(String::strip)
            .toList();
    assertThat(allowed)
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(BacklogCandidateType.values())
                .map(type -> "'" + type.name() + "'")
                .toList());
  }

  @Test
  @DisplayName("タイトルは最大文字数（BacklogCandidate.TITLE_MAX_LENGTH）のVARCHAR NOT NULLで持つ（INF-SR-07 #4 必須、ADR-002）")
  void shouldDefineTitleWithMaxLength() {
    assertThat(column("TITLE"))
        .isEqualTo("VARCHAR(" + BacklogCandidate.TITLE_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("説明は上限を設けないTEXTでNULLを許す（INF-SR-07 #5 任意、計画R5）")
  void shouldDefineDescriptionAsNullableText() {
    assertThat(column("DESCRIPTION")).startsWith("TEXT").doesNotContain("NOT NULL");
  }

  @Test
  @DisplayName("優先順位はNOT NULLの整数で持ち、下限（BacklogCandidate.PRIORITY_MIN）以上のCHECK制約を張る（UC-SR-010 基本フロー7・制約2、設計判断D7）")
  void shouldDefinePriorityAsRequiredWithMinCheck() {
    assertThat(column("PRIORITY")).startsWith("INTEGER").contains("NOT NULL");
    assertThat(script).contains("CHECK (PRIORITY >= " + BacklogCandidate.PRIORITY_MIN + ")");
  }

  @Test
  @DisplayName("作成日時はTIMESTAMP NOT NULLで持つ（INF-SR-07 #7）")
  void shouldDefineCreatedAt() {
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ（項目辞書の共通項目 version）")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }
}
