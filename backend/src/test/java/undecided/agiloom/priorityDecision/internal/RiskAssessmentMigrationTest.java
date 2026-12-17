package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskLevel;

/**
 * リスク評価結果（INF-PR-04）の Flyway マイグレーションスクリプトのテスト（UC-PR-006 リスクを評価する）。
 *
 * <p>テストプロファイルは Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある CHECK・DEFAULT・一意制約は実行時の
 * DB に現れない。そのため、クラスパス上のスクリプトの内容で検証する（KanoClassificationResultMigrationTest と同じ方針）。スクリプトの
 * ファイル名は固定せず、対象のテーブルを作成するスクリプトを ag フォルダから探す。列と制約は docs/plans/issue-1021-plan.md の
 * マイグレーションの設計（M2・M4〜M7・M10）に従い、桁数・範囲・コード値は RiskAssessment の定数と RiskLevel と比べて数値・値を
 * 直書きしない（ADR-002・ADR-003）。
 */
@Tag("small")
@DisplayName("リスク評価結果のマイグレーションスクリプトのテスト（UC-PR-006）")
class RiskAssessmentMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final Pattern CREATE_TABLE =
      Pattern.compile("CREATE TABLE (IF NOT EXISTS )?UNDECIDED_AG\\.RISK_ASSESSMENTS ?\\(");

  /** spec1021-task.md「実装方針」で示された既存の最新バージョン（V20261225100000）。これより後にする。 */
  private static final long LATEST_EXISTING_VERSION = 20261225100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
  }

  /** リスク評価結果のテーブルを作成するスクリプトを 1 つだけ探す。 */
  private Resource script() {
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> CREATE_TABLE.matcher(normalized(resource)).find())
            .toList();
    assertThat(candidates)
        .as("risk_assessments を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    return candidates.get(0);
  }

  /** CREATE TABLE 文の括弧の中（列と表の制約の定義）を返す。 */
  private String table() {
    String script = normalized(script());
    Matcher matcher = CREATE_TABLE.matcher(script);
    assertThat(matcher.find()).isTrue();
    int start = matcher.end();
    return script.substring(start, script.indexOf(");", start));
  }

  /** CREATE TABLE 文の括弧の中を、括弧の外のカンマで定義ごとに分ける。 */
  private static List<String> definitions(String table) {
    List<String> definitions = new ArrayList<>();
    int depth = 0;
    int start = 0;
    for (int i = 0; i < table.length(); i++) {
      char c = table.charAt(i);
      if (c == '(') {
        depth++;
      } else if (c == ')') {
        depth--;
      } else if (c == ',' && depth == 0) {
        definitions.add(table.substring(start, i).strip());
        start = i + 1;
      }
    }
    definitions.add(table.substring(start).strip());
    return definitions;
  }

  /** 列の定義の列名（表の制約の定義を除く）。 */
  private static List<String> columnNames(String table) {
    return definitions(table).stream()
        .filter(
            definition ->
                !definition.startsWith("CONSTRAINT")
                    && !definition.startsWith("UNIQUE")
                    && !definition.startsWith("CHECK")
                    && !definition.startsWith("PRIMARY KEY"))
        .map(definition -> definition.split(" ")[0])
        .toList();
  }

  /** 指定した列の定義（列名を除く）を返す。 */
  private static String column(String table, String name) {
    return definitions(table).stream()
        .filter(definition -> definition.startsWith(name + " "))
        .findFirst()
        .map(definition -> definition.substring(name.length()).strip())
        .orElseThrow(() -> new AssertionError("列 " + name + " の定義がない"));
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

  /**
   * 列の範囲の CHECK 制約の下限と上限を返す。「列 BETWEEN 下限 AND 上限」と「列 >= 下限 AND 列 <= 上限」のどちらの書き方でも
   * 読み取る。
   */
  private static List<BigDecimal> checkedRange(String table, String columnName) {
    String number = "(-?[0-9]+(?:\\.[0-9]+)?)";
    Matcher between =
        Pattern.compile(
                "CHECK \\(\\s*\\(?\\s*" + columnName + " BETWEEN " + number + " AND " + number)
            .matcher(table);
    if (between.find()) {
      return List.of(new BigDecimal(between.group(1)), new BigDecimal(between.group(2)));
    }
    Matcher comparison =
        Pattern.compile(
                "CHECK \\(\\s*\\(?\\s*"
                    + columnName
                    + " ?>= ?"
                    + number
                    + "\\)? AND \\(?"
                    + columnName
                    + " ?<= ?"
                    + number)
            .matcher(table);
    assertThat(comparison.find()).as("%s の範囲の CHECK 制約がある", columnName).isTrue();
    return List.of(new BigDecimal(comparison.group(1)), new BigDecimal(comparison.group(2)));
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
          .replaceAll("--[^\\n]*", "")
          .replaceAll("\\s+", " ")
          .replaceAll(" ?, ?", ",")
          .toUpperCase(Locale.ROOT);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String numeric(int integerDigits) {
    return "NUMERIC("
        + (integerDigits + RiskAssessment.FRACTION_DIGITS)
        + ","
        + RiskAssessment.FRACTION_DIGITS
        + ")";
  }

  @Test
  @DisplayName("バージョンはV20261225100000より後で、ag フォルダの他のスクリプトと重複しない（spec 実装方針）")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    Resource script = script();
    long number = versionNumber(script);

    assertThat(version(script)).matches("V\\d{14}");
    assertThat(number).isGreaterThan(LATEST_EXISTING_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(script))
                .mapToLong(RiskAssessmentMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("列はID・要求項目ID・リスクレベル・発生確率・影響度・評価者・評価日時・version・作成日時・更新日時だけで、リスク内容・備考・判断理由・状態の列を持たない（M2・M6）")
  void shouldDefineOnlyPlannedColumns() {
    assertThat(columnNames(table()))
        .containsExactlyInAnyOrder(
            "ID",
            "BACKLOG_ITEM_ID",
            "RISK_LEVEL",
            "PROBABILITY",
            "IMPACT",
            "EVALUATED_BY",
            "EVALUATED_AT",
            "VERSION",
            "CREATED_AT",
            "UPDATED_AT");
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
  @DisplayName("要求項目ごとに評価結果を1つにする一意制約（backlog_item_id）を持つ（M7）")
  void shouldBeUniqueByBacklogItem() {
    assertThat(table()).containsPattern("UNIQUE ?\\(\\s*BACKLOG_ITEM_ID\\s*\\)");
  }

  @Test
  @DisplayName("リスクレベルはVARCHAR(RISK_LEVEL_MAX_LENGTH) NOT NULLで、CHECK制約の値はRiskLevelのコード値と一致する（UC-PR-006 制約1・代替フロー4a、ADR-002・ADR-003、M4・M5）")
  void shouldConstrainRiskLevelToCodes() {
    assertThat(column(table(), "RISK_LEVEL"))
        .startsWith("VARCHAR(" + RiskAssessment.RISK_LEVEL_MAX_LENGTH + ") NOT NULL");
    assertThat(checkedCodes(table(), "RISK_LEVEL"))
        .containsExactlyInAnyOrder(
            Arrays.stream(RiskLevel.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("発生確率はNULLを許すNUMERIC（整数PROBABILITY_INTEGER_DIGITS桁・小数FRACTION_DIGITS桁）で、CHECK制約の範囲はPROBABILITY_MIN〜PROBABILITY_MAX（INF-PR-04 0〜1、M3・M4）")
  void shouldDefineProbability() {
    assertThat(column(table(), "PROBABILITY"))
        .startsWith(numeric(RiskAssessment.PROBABILITY_INTEGER_DIGITS))
        .doesNotContain("NOT NULL");
    List<BigDecimal> range = checkedRange(table(), "PROBABILITY");
    assertThat(range.get(0)).isEqualByComparingTo(RiskAssessment.PROBABILITY_MIN);
    assertThat(range.get(1)).isEqualByComparingTo(RiskAssessment.PROBABILITY_MAX);
  }

  @Test
  @DisplayName("影響度はNULLを許すNUMERIC（整数IMPACT_INTEGER_DIGITS桁・小数FRACTION_DIGITS桁）で、CHECK制約の範囲はIMPACT_MIN〜IMPACT_MAX（INF-PR-04 1〜10、M3・M4）")
  void shouldDefineImpact() {
    assertThat(column(table(), "IMPACT"))
        .startsWith(numeric(RiskAssessment.IMPACT_INTEGER_DIGITS))
        .doesNotContain("NOT NULL");
    List<BigDecimal> range = checkedRange(table(), "IMPACT");
    assertThat(range.get(0)).isEqualByComparingTo(RiskAssessment.IMPACT_MIN);
    assertThat(range.get(1)).isEqualByComparingTo(RiskAssessment.IMPACT_MAX);
  }

  @Test
  @DisplayName("評価者をBIGINT NOT NULL（従業員のSnowflake ID）、評価日時をTIMESTAMP NOT NULLで持つ（BUC-PR-02 制約2、M8）")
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

  @Test
  @DisplayName("リスク評価はpriority_scoresとは別のテーブルに持ち、このスクリプトはpriority_scoresを変更しない（M10）")
  void shouldNotAlterPriorityScores() {
    assertThat(normalized(script()))
        .doesNotContainPattern("ALTER TABLE (IF EXISTS )?UNDECIDED_AG\\.PRIORITY_SCORES");
  }
}
