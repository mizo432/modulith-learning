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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaStatus;

/**
 * 評価基準（INF-PR-01）の Flyway マイグレーションスクリプトのテスト（UC-PR-001）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReleaseSuccessMetricMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、対象のテーブルを作成するスクリプトを ag
 * フォルダから探す。桁数は EvaluationCriteria の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("評価基準のマイグレーションスクリプトのテスト（UC-PR-001）")
class EvaluationCriteriaMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final Pattern CREATE_CRITERIA_TABLE =
      Pattern.compile("CREATE TABLE (IF NOT EXISTS )?UNDECIDED_AG\\.EVALUATION_CRITERIA ?\\(");
  private static final Pattern CREATE_ITEMS_TABLE =
      Pattern.compile(
          "CREATE TABLE (IF NOT EXISTS )?UNDECIDED_AG\\.EVALUATION_CRITERION_ITEMS ?\\(");

  /** spec1016-task.md「実装方針」で示された既存の最新バージョン（V20261222100000）。これより後にする。 */
  private static final long LATEST_EXISTING_VERSION = 20261222100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
  }

  /** 指定したテーブルを作成するスクリプトを 1 つだけ探す。 */
  private Resource scriptCreating(Pattern createTable) {
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> createTable.matcher(normalized(resource)).find())
            .toList();
    assertThat(candidates)
        .as("%s に当たるマイグレーションスクリプトが ag フォルダに 1 つある", createTable.pattern())
        .hasSize(1);
    return candidates.get(0);
  }

  /** CREATE TABLE 文の本体（次の「);」まで）を返す。 */
  private String table(Pattern createTable) {
    String script = normalized(scriptCreating(createTable));
    Matcher matcher = createTable.matcher(script);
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
  @DisplayName("評価基準と評価項目のテーブルを同じスクリプトで作り、バージョンはV20261222100000より後で、ag フォルダの他のスクリプトと重複しない（spec 実装方針）")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    Resource script = scriptCreating(CREATE_CRITERIA_TABLE);
    long number = versionNumber(script);

    assertThat(scriptCreating(CREATE_ITEMS_TABLE)).isEqualTo(script);
    assertThat(version(script)).matches("V\\d{14}");
    assertThat(number).isGreaterThan(LATEST_EXISTING_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(script))
                .mapToLong(EvaluationCriteriaMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Nested
  @DisplayName("evaluation_criteria（評価基準）")
  class CriteriaTable {

    private String table() {
      return EvaluationCriteriaMigrationTest.this.table(CREATE_CRITERIA_TABLE);
    }

    @Test
    @DisplayName("IDを主キー、プロダクトIDをBIGINT NOT NULLで持つ（Snowflake ID、DBの自動採番を使わない）")
    void shouldDefineIdAndProductId() {
      assertThat(column(table(), "ID")).startsWith("BIGINT").contains("PRIMARY KEY");
      assertThat(column(table(), "ID")).doesNotContain("IDENTITY").doesNotContain("SERIAL");
      assertThat(column(table(), "PRODUCT_ID")).startsWith("BIGINT NOT NULL");
    }

    @Test
    @DisplayName("プロダクトIDは他モジュールのテーブルのため外部キーを張らない（スキーマ・モジュールをまたぐFKを張らない）")
    void shouldNotReferenceOtherModuleTable() {
      assertThat(table()).doesNotContain("REFERENCES");
    }

    @Test
    @DisplayName("プロダクトごとに評価基準を1つにする一意制約（product_id）を持つ（前置条件: 評価基準が未定義であること）")
    void shouldBeUniqueByProduct() {
      assertThat(table())
          .containsPattern(
              "CONSTRAINT UK_EVALUATION_CRITERIA_PRODUCT UNIQUE ?\\(\\s*PRODUCT_ID\\s*\\)");
    }

    @Test
    @DisplayName("状態はNOT NULLで、CHECK制約の値はEvaluationCriteriaStatusのコード値と一致する（ADR-003）")
    void shouldConstrainStatusToStatusCodes() {
      assertThat(column(table(), "STATUS"))
          .startsWith("VARCHAR(" + EvaluationCriteria.STATUS_MAX_LENGTH + ") NOT NULL");
      assertThat(checkedCodes(table(), "STATUS"))
          .containsExactlyInAnyOrder(
              Arrays.stream(EvaluationCriteriaStatus.values())
                  .map(Enum::name)
                  .toArray(String[]::new));
    }

    @Test
    @DisplayName("備考は定数の最大文字数のVARCHARで、NULLを許す（INF-PR-01 備考は任意、ADR-002）")
    void shouldDefineOptionalRemarks() {
      assertThat(column(table(), "REMARKS"))
          .startsWith("VARCHAR(" + EvaluationCriteria.REMARKS_MAX_LENGTH + ")")
          .doesNotContain("NOT NULL");
    }

    @Test
    @DisplayName("定義者をBIGINT NOT NULL（従業員のSnowflake ID）、定義日時・更新日時をTIMESTAMP NOT NULLで持つ（INF-PR-01 定義者・定義日時）")
    void shouldDefineCreatedByAndTimestamps() {
      assertThat(column(table(), "CREATED_BY")).isEqualTo("BIGINT NOT NULL");
      assertThat(column(table(), "CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
      assertThat(column(table(), "UPDATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    }

    @Test
    @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ")
    void shouldDefineVersionColumnInitializedToZero() {
      assertThat(column(table(), "VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
    }
  }

  @Nested
  @DisplayName("evaluation_criterion_items（評価項目）")
  class ItemsTable {

    private String table() {
      return EvaluationCriteriaMigrationTest.this.table(CREATE_ITEMS_TABLE);
    }

    @Test
    @DisplayName("IDを主キーで持ち、評価基準IDは同じモジュールのevaluation_criteria(id)を参照する（同一スキーマ内のFK）")
    void shouldReferenceCriteriaInSameSchema() {
      assertThat(column(table(), "ID")).startsWith("BIGINT").contains("PRIMARY KEY");
      assertThat(column(table(), "EVALUATION_CRITERIA_ID")).startsWith("BIGINT NOT NULL");
      assertThat(table())
          .containsPattern("REFERENCES UNDECIDED_AG\\.EVALUATION_CRITERIA ?\\( ?ID ?\\)");
      assertThat(table()).doesNotContainPattern("REFERENCES UNDECIDED_(?!AG\\.EVALUATION_CRITERIA)");
    }

    @Test
    @DisplayName("カテゴリはNOT NULLで、CHECK制約の値はEvaluationCategoryのコード値と一致する（VAR-PR-02、ADR-003）")
    void shouldConstrainCategoryToCategoryCodes() {
      assertThat(column(table(), "CATEGORY"))
          .startsWith("VARCHAR(" + EvaluationCriteria.CATEGORY_MAX_LENGTH + ") NOT NULL");
      assertThat(checkedCodes(table(), "CATEGORY"))
          .containsExactlyInAnyOrder(
              Arrays.stream(EvaluationCategory.values()).map(Enum::name).toArray(String[]::new));
    }

    @Test
    @DisplayName("項目名は定数の最大文字数のVARCHAR NOT NULLで持つ（BR-PR-01 名前は必須、ADR-002）")
    void shouldDefineRequiredName() {
      assertThat(column(table(), "NAME"))
          .isEqualTo("VARCHAR(" + EvaluationCriteria.ITEM_NAME_MAX_LENGTH + ") NOT NULL");
    }

    @Test
    @DisplayName("重みは定数の桁数のNUMERIC NOT NULLで、0より大きく100以下であることをCHECK制約で保証する（UC 制約2、ADR-002）")
    void shouldDefineWeightAsDecimal() {
      int precision =
          EvaluationCriteria.WEIGHT_INTEGER_DIGITS + EvaluationCriteria.WEIGHT_FRACTION_DIGITS;
      assertThat(table())
          .containsPattern(
              "(?<![A-Z_])WEIGHT NUMERIC\\("
                  + precision
                  + ", ?"
                  + EvaluationCriteria.WEIGHT_FRACTION_DIGITS
                  + "\\) NOT NULL");
      assertThat(table())
          .containsPattern("CHECK \\(\\s*WEIGHT > 0 AND WEIGHT <= 100(\\.0+)?\\s*\\)");
    }

    @Test
    @DisplayName("表示順をINTEGER NOT NULLで持つ（入力の順に返す）")
    void shouldDefineDisplayOrder() {
      assertThat(column(table(), "DISPLAY_ORDER")).matches("INT(EGER)? NOT NULL");
    }

    @Test
    @DisplayName("同じ評価基準でカテゴリと項目名の組を一意にする制約を持つ（INF-PR-02 単一性）")
    void shouldBeUniqueByCriteriaCategoryAndName() {
      assertThat(table())
          .containsPattern(
              "UNIQUE ?\\(\\s*EVALUATION_CRITERIA_ID\\s*,\\s*CATEGORY\\s*,\\s*NAME\\s*\\)");
    }
  }
}
