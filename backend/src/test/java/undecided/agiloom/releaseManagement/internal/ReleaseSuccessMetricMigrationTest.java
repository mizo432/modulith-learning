package undecided.agiloom.releaseManagement.internal;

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
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricStatus;

/**
 * 成功指標（INF-AD-05）の Flyway マイグレーションスクリプトのテスト（UC-AD-010）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （DeployResultMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、release_success_metrics を作成するスクリプトを ag
 * フォルダから探す。桁数は ReleaseSuccessMetric の定数と比べ、数値を直書きしない（ADR-002）。AG-01 の success_metrics とは別の
 * テーブルにする（docs/plans/issue-783-plan.md）。
 */
@Tag("small")
@DisplayName("成功指標のマイグレーションスクリプトのテスト（UC-AD-010）")
class ReleaseSuccessMetricMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE =
      "CREATE TABLE UNDECIDED_AG.RELEASE_SUCCESS_METRICS (";

  /** spec783-task.md「実装場所」で示された下限（V20261217100000 以降）の直前。 */
  private static final long VERSION_LOWER_BOUND_EXCLUSIVE = 20261217099999L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** release_success_metrics を作成するスクリプト。 */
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
        .as("release_success_metrics を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  private static long versionNumber(Resource resource) {
    return Long.parseLong(version(resource).substring(1));
  }

  /** CREATE TABLE 文の本体（次の「);」まで）を返す。 */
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
  @DisplayName("スクリプトのバージョンはV20261217100000以降（spec783-task.md 実装場所）で、ag フォルダの他のスクリプトと重複しない")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    String version = version(scriptResource);
    long number = versionNumber(scriptResource);

    assertThat(version).matches("V\\d{14}");
    assertThat(number).isGreaterThan(VERSION_LOWER_BOUND_EXCLUSIVE);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(scriptResource))
                .mapToLong(ReleaseSuccessMetricMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("IDを主キー、リリース計画IDをBIGINT NOT NULLで持つ（INF-AD-05 ID、INF-AD-01 と多対1）")
  void shouldDefineIdAndReleasePlanId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("RELEASE_PLAN_ID")).startsWith("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("リリース計画IDは同じモジュールのreleases(id)を参照する外部キーを持つ（同一スキーマ内のFK）")
  void shouldReferenceReleasesInSameSchema() {
    assertThat(table()).containsPattern("REFERENCES UNDECIDED_AG\\.RELEASES ?\\( ?ID ?\\)");
    assertThat(table()).doesNotContainPattern("REFERENCES UNDECIDED_(?!AG\\.)");
  }

  @Test
  @DisplayName("同じ計画で同じ指標名を一意にする制約（release_plan_id, name）を持ち、計画IDだけの一意制約は張らない（INF-AD-05 同一性、多対1）")
  void shouldBeUniqueByReleasePlanAndName() {
    assertThat(table())
        .containsPattern(
            "CONSTRAINT UK_RELEASE_SUCCESS_METRICS_PLAN_NAME UNIQUE ?\\(\\s*RELEASE_PLAN_ID\\s*,\\s*NAME\\s*\\)");
    assertThat(table()).doesNotContainPattern("UNIQUE ?\\(\\s*RELEASE_PLAN_ID\\s*\\)");
    assertThat(column("RELEASE_PLAN_ID")).doesNotContain("UNIQUE");
  }

  @Test
  @DisplayName("指標名・測定方法・単位は定数の最大文字数のVARCHAR NOT NULLで持つ（INF-AD-05 必須、ADR-002）")
  void shouldDefineRequiredTextColumns() {
    assertThat(column("NAME"))
        .isEqualTo("VARCHAR(" + ReleaseSuccessMetric.NAME_MAX_LENGTH + ") NOT NULL");
    assertThat(column("MEASUREMENT_METHOD"))
        .isEqualTo("VARCHAR(" + ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH + ") NOT NULL");
    assertThat(column("UNIT"))
        .isEqualTo("VARCHAR(" + ReleaseSuccessMetric.UNIT_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("測定頻度は定数の最大文字数のVARCHAR NOT NULLで、値集合のCHECK制約を付けない（カテゴリーのコード値、ADR-004）")
  void shouldDefineMeasurementFrequencyWithoutCheck() {
    assertThat(column("MEASUREMENT_FREQUENCY"))
        .isEqualTo("VARCHAR(" + ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH + ") NOT NULL");
    assertThat(table()).doesNotContainPattern("CHECK \\(\\s*MEASUREMENT_FREQUENCY");
  }

  @Test
  @DisplayName("目標値はBIGINT NOT NULLで、0より大きいことをCHECK制約で保証する（UC 制約2 正の整数）")
  void shouldDefineTargetValueAsPositiveBigint() {
    assertThat(column("TARGET_VALUE")).startsWith("BIGINT NOT NULL");
    assertThat(table()).containsPattern("CHECK \\(\\s*TARGET_VALUE > 0\\s*\\)");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はReleaseSuccessMetricStatusのコード値と一致する（INF-AD-05 状態、ADR-003）")
  void shouldConstrainStatusToStatusCodes() {
    // 列定義に続けて CHECK を書くと、IN の値の区切りのカンマで列定義の取り出しが切れるため、前方一致で確かめる
    assertThat(column("STATUS"))
        .startsWith("VARCHAR(" + ReleaseSuccessMetric.STATUS_MAX_LENGTH + ") NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(ReleaseSuccessMetricStatus.values())
                .map(Enum::name)
                .toArray(String[]::new));
  }

  @Test
  @DisplayName("作成者をBIGINT NOT NULL（従業員のSnowflake ID）、作成日時・更新日時をTIMESTAMP NOT NULLで持つ（INF-AD-05 作成者・作成日時 必須）")
  void shouldDefineCreatedByAndTimestamps() {
    assertThat(column("CREATED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("UPDATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }

  @Test
  @DisplayName("UC-AD-010の範囲外の任意属性（現状値・対象期間）の列を持たない（docs/plans/issue-783-plan.md R8）")
  void shouldNotDefineOutOfScopeColumns() {
    assertThat(table())
        .doesNotContainPattern("(?<![A-Z_])CURRENT_VALUE ")
        .doesNotContainPattern("(?<![A-Z_])PERIOD_START")
        .doesNotContainPattern("(?<![A-Z_])PERIOD_END");
  }

  @Test
  @DisplayName("AG-01の既存テーブル success_metrics を変更しない（別のテーブルとして作る）")
  void shouldNotAlterExistingSuccessMetricsTable() {
    assertThat(script).doesNotContainPattern("UNDECIDED_AG\\.SUCCESS_METRICS(?![A-Z_])");
  }
}
