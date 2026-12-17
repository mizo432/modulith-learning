package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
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
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostUnit;

/**
 * コスト見積り（INF-PR-05）の Flyway マイグレーションスクリプトのテスト（UC-PR-007 コストを見積もる）。
 *
 * <p>テストプロファイルは Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある CHECK・DEFAULT・一意制約は実行時の
 * DB に現れない。そのため、クラスパス上のスクリプトの内容で検証する（RiskAssessmentMigrationTest と同じ方針）。スクリプトの
 * ファイル名は固定せず、対象のテーブルを作成するスクリプトを ag フォルダから探す。列と制約は docs/plans/issue-1022-plan.md の
 * マイグレーションの設計（M3〜M7・M9・M10）に従い、下限・最大文字数・コード値は CostEstimate の定数と CostUnit と比べて数値・値を
 * 直書きしない（ADR-002・ADR-003）。
 */
@Tag("small")
@DisplayName("コスト見積りのマイグレーションスクリプトのテスト（UC-PR-007）")
class CostEstimateMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final Pattern CREATE_TABLE =
      Pattern.compile("CREATE TABLE (IF NOT EXISTS )?UNDECIDED_AG\\.COST_ESTIMATES ?\\(");

  /** spec1022-task.md 手順4 で示された既存の最新バージョンの直前（次は V20261227100000 以降）。これより後にする。 */
  private static final long LATEST_EXISTING_VERSION = 20261226100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
  }

  /** コスト見積りのテーブルを作成するスクリプトを 1 つだけ探す。 */
  private Resource script() {
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> CREATE_TABLE.matcher(normalized(resource)).find())
            .toList();
    assertThat(candidates)
        .as("cost_estimates を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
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
   * 列の下限の CHECK 制約「列 >= 下限」の下限を返す。NULL を許す列のために「列 IS NULL OR 列 >= 下限」と書いても読み取る（PostgreSQL の
   * CHECK は NULL を通すため、どちらの書き方でも同じ制約になる）。
   */
  private static long checkedMin(String table, String columnName) {
    Matcher matcher =
        Pattern.compile(
                "CHECK \\(\\s*\\(?\\s*(?:"
                    + columnName
                    + " IS NULL OR \\(?\\s*)?"
                    + columnName
                    + " ?>= ?(-?[0-9]+)")
            .matcher(table);
    assertThat(matcher.find()).as("%s の下限の CHECK 制約がある", columnName).isTrue();
    return Long.parseLong(matcher.group(1));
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

  @Test
  @DisplayName("バージョンはV20261226100000より後で、ag フォルダの他のスクリプトと重複しない（spec 手順4）")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    Resource script = script();
    long number = versionNumber(script);

    assertThat(version(script)).matches("V\\d{14}");
    assertThat(number).isGreaterThan(LATEST_EXISTING_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(script))
                .mapToLong(CostEstimateMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("列はID・要求項目ID・実装コスト・維持コスト・単位・見積もり者・見積もり日時・version・作成日時・更新日時だけで、備考・状態の列を持たない（M6・M7）")
  void shouldDefineOnlyPlannedColumns() {
    assertThat(columnNames(table()))
        .containsExactlyInAnyOrder(
            "ID",
            "BACKLOG_ITEM_ID",
            "IMPLEMENTATION_COST",
            "MAINTENANCE_COST",
            "COST_UNIT",
            "ESTIMATED_BY",
            "ESTIMATED_AT",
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
  @DisplayName("要求項目ごとに見積りを1つにする一意制約（backlog_item_id）を持つ（INF-PR-05 単一性、M10）")
  void shouldBeUniqueByBacklogItem() {
    assertThat(table()).containsPattern("UNIQUE ?\\(\\s*BACKLOG_ITEM_ID\\s*\\)");
  }

  @Test
  @DisplayName("実装コストはINTEGER NOT NULLで、CHECK制約の下限はCOST_MIN（INF-PR-05 Integer・必須、代替フロー3a、M3・M4）")
  void shouldDefineImplementationCost() {
    assertThat(column(table(), "IMPLEMENTATION_COST")).startsWith("INTEGER NOT NULL");
    assertThat(checkedMin(table(), "IMPLEMENTATION_COST")).isEqualTo(CostEstimate.COST_MIN);
  }

  @Test
  @DisplayName("維持コストはNULLを許すINTEGERで、CHECK制約の下限はCOST_MIN（INF-PR-05 Integer・任意、M3・M4）")
  void shouldDefineMaintenanceCost() {
    assertThat(column(table(), "MAINTENANCE_COST"))
        .startsWith("INTEGER")
        .doesNotContain("NOT NULL");
    assertThat(checkedMin(table(), "MAINTENANCE_COST")).isEqualTo(CostEstimate.COST_MIN);
  }

  @Test
  @DisplayName("単位はVARCHAR(COST_UNIT_MAX_LENGTH) NOT NULLで、CHECK制約の値はCostUnitのコード値と一致する（UC-PR-007 制約1、ADR-002・ADR-003、M5）")
  void shouldConstrainCostUnitToCodes() {
    assertThat(column(table(), "COST_UNIT"))
        .startsWith("VARCHAR(" + CostEstimate.COST_UNIT_MAX_LENGTH + ") NOT NULL");
    assertThat(checkedCodes(table(), "COST_UNIT"))
        .containsExactlyInAnyOrder(
            Arrays.stream(CostUnit.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("見積もり者をBIGINT NOT NULL（従業員のSnowflake ID）、見積もり日時をTIMESTAMP NOT NULLで持つ（INF-PR-05 必須属性、BUC-PR-02 制約2）")
  void shouldDefineEstimatedByAndAt() {
    assertThat(column(table(), "ESTIMATED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column(table(), "ESTIMATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("作成日時・更新日時をTIMESTAMP NOT NULLで持つ（M7）")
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
  @DisplayName("コスト見積りはpriority_scores・risk_assessmentsとは別のテーブルに持ち、このスクリプトはそれらを変更しない（M9）")
  void shouldNotAlterOtherTables() {
    assertThat(normalized(script()))
        .doesNotContainPattern("ALTER TABLE (IF EXISTS )?UNDECIDED_AG\\.PRIORITY_SCORES")
        .doesNotContainPattern("ALTER TABLE (IF EXISTS )?UNDECIDED_AG\\.RISK_ASSESSMENTS");
  }
}
