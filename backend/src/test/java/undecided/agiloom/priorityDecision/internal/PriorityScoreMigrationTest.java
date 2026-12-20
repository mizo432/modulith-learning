package undecided.agiloom.priorityDecision.internal;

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
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.PriorityScoreStatus;

/**
 * 優先順位スコア（INF-PR-02）の Flyway マイグレーションスクリプトのテスト（UC-PR-004 価値を評価する）。
 *
 * <p>テストプロファイルは Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある CHECK・DEFAULT・一意制約は実行時の
 * DB に現れない。そのため、クラスパス上のスクリプトの内容で検証する（EvaluationCriteriaMigrationTest と同じ方針）。スクリプトのファイル名は
 * 固定せず、対象のテーブルを作成するスクリプトを ag フォルダから探す。列と制約は docs/plans/issue-1019-plan.md D5 に従い、範囲・桁数は
 * PriorityScore の定数と比べて数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("優先順位スコアのマイグレーションスクリプトのテスト（UC-PR-004）")
class PriorityScoreMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final Pattern CREATE_SCORES_TABLE =
      Pattern.compile("CREATE TABLE (IF NOT EXISTS )?UNDECIDED_AG\\.PRIORITY_SCORES ?\\(");

  /** spec1019-task.md「実装方針」で示された既存の最新バージョン（V20261223100000）。これより後にする。 */
  private static final long LATEST_EXISTING_VERSION = 20261223100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
  }

  /** 優先順位スコアのテーブルを作成するスクリプトを 1 つだけ探す。 */
  private Resource script() {
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> CREATE_SCORES_TABLE.matcher(normalized(resource)).find())
            .toList();
    assertThat(candidates)
        .as("priority_scores を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    return candidates.get(0);
  }

  /** CREATE TABLE 文の本体（次の「);」まで）を返す。 */
  private String table() {
    String script = normalized(script());
    Matcher matcher = CREATE_SCORES_TABLE.matcher(script);
    assertThat(matcher.find()).isTrue();
    int start = matcher.start();
    return script.substring(start, script.indexOf(");", start));
  }

  /** CREATE TABLE 文のうち、指定した列の定義（列名の後ろから次のカンマまで）を返す。 */
  private static String column(String table, String name) {
    Matcher matcher = Pattern.compile("(?<![A-Z_])" + name + " ([^,]*)").matcher(table);
    assertThat(matcher.find()).as("列 %s の定義がある", name).isTrue();
    return matcher.group(1).strip();
  }

  /** CHECK (列 IN (...)) の値の一覧を返す。 */
  private static List<String> checkedCodes(String table, String columnName) {
    Matcher matcher =
        Pattern.compile("CHECK \\(\\s*" + columnName + " IN \\(([^)]*)\\)").matcher(table);
    assertThat(matcher.find()).as("%s の CHECK 制約がある", columnName).isTrue();
    return Arrays.stream(matcher.group(1).split(","))
        .map(code -> code.strip().replace("'", ""))
        .toList();
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  private static long versionNumber(Resource resource) {
    return Long.parseLong(version(resource).substring(1));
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
  @DisplayName("バージョンはV20261223100000より後で、ag フォルダの他のスクリプトと重複しない（spec 実装方針）")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    Resource script = script();
    long number = versionNumber(script);

    assertThat(version(script)).matches("V\\d{14}");
    assertThat(number).isGreaterThan(LATEST_EXISTING_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(script))
                .mapToLong(PriorityScoreMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("IDを主キー、要求項目IDをBIGINT NOT NULLで持つ（Snowflake ID、DBの自動採番を使わない）")
  void shouldDefineIdAndBacklogItemId() {
    assertThat(column(table(), "ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column(table(), "ID")).doesNotContain("IDENTITY").doesNotContain("SERIAL");
    assertThat(column(table(), "BACKLOG_ITEM_ID")).startsWith("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("要求項目は他モジュール（requirementBacklog）のテーブルのため外部キーを張らない（スキーマ・モジュールをまたぐFKを張らない）")
  void shouldNotReferenceOtherModuleTable() {
    assertThat(table()).doesNotContain("REFERENCES");
  }

  @Test
  @DisplayName("要求項目ごとにスコアを1つにする一意制約（backlog_item_id）を持つ（INF-PR-02 単一性）")
  void shouldBeUniqueByBacklogItem() {
    assertThat(table()).containsPattern("UNIQUE ?\\(\\s*BACKLOG_ITEM_ID\\s*\\)");
  }

  @Test
  @DisplayName("価値スコアはSMALLINT NOT NULLで、定数の下限〜上限であることをCHECK制約で保証する（UC-PR-004 制約1、ADR-002）")
  void shouldConstrainValueScoreToRange() {
    assertThat(column(table(), "VALUE_SCORE")).startsWith("SMALLINT NOT NULL");
    int min = PriorityScore.VALUE_SCORE_MIN;
    int max = PriorityScore.VALUE_SCORE_MAX;
    assertThat(table())
        .containsPattern(
            "CHECK \\(\\s*(VALUE_SCORE BETWEEN "
                + min
                + " AND "
                + max
                + "|VALUE_SCORE >= "
                + min
                + " AND VALUE_SCORE <= "
                + max
                + ")\\s*\\)");
  }

  @Test
  @DisplayName("状態はNOT NULLで、作成時のCHECK制約の値は評価中（EVALUATING）だけ（UC-PR-004 時点のスクリプト。未決定は UC-PR-008 のスクリプトで加え、PriorityCalculationMigrationTest で全コード値と照合する）")
  void shouldConstrainStatusToStatusCodes() {
    assertThat(column(table(), "STATUS"))
        .startsWith("VARCHAR(" + PriorityScore.STATUS_MAX_LENGTH + ") NOT NULL");
    assertThat(checkedCodes(table(), "STATUS"))
        .containsExactly(PriorityScoreStatus.EVALUATING.name());
  }

  @Test
  @DisplayName("評価者をBIGINT NOT NULL（従業員のSnowflake ID）、評価日時をTIMESTAMP NOT NULLで持つ（BUC-PR-02 制約2）")
  void shouldDefineEvaluatedByAndAt() {
    assertThat(column(table(), "EVALUATED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column(table(), "EVALUATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("作成日時・更新日時をTIMESTAMP NOT NULLで持つ")
  void shouldDefineTimestamps() {
    assertThat(column(table(), "CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column(table(), "UPDATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column(table(), "VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }
}
