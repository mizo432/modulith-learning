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
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.HypothesisVerificationStatus;

/**
 * 仮説検証（INF-AD-06）の Flyway マイグレーションスクリプトのテスト（UC-AD-013）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReleaseSuccessMetricMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、hypothesis_verifications を作成する
 * スクリプトを ag フォルダから探す。桁数は HypothesisVerification の定数と比べ、数値を直書きしない（ADR-002）。AG-01 の hypotheses
 * とは別のテーブルにする（docs/plans/issue-786-plan.md H11）。
 */
@Tag("small")
@DisplayName("仮説検証のマイグレーションスクリプトのテスト（UC-AD-013）")
class HypothesisVerificationMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE =
      "CREATE TABLE UNDECIDED_AG.HYPOTHESIS_VERIFICATIONS (";

  /** 既存の最大バージョン（V20261217100000__add_release_success_metrics_table.sql）。spec786-task.md「実装場所」。 */
  private static final long EXISTING_MAX_VERSION = 20261217100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** hypothesis_verifications を作成するスクリプト。 */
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
        .as("hypothesis_verifications を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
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
  @DisplayName("スクリプトのバージョンは既存の最大（V20261217100000）より大きく、ag フォルダの他のスクリプトと重複しない（spec786-task.md 実装場所）")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    String version = version(scriptResource);
    long number = versionNumber(scriptResource);

    assertThat(version).matches("V\\d{14}");
    assertThat(number).isGreaterThan(EXISTING_MAX_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(scriptResource))
                .mapToLong(HypothesisVerificationMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("IDを主キー、リリース計画IDをBIGINT NOT NULLで持つ（INF-AD-06 ID、INF-AD-01 と多対1）")
  void shouldDefineIdAndReleasePlanId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("RELEASE_PLAN_ID")).startsWith("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("リリース計画IDは同じモジュールのreleases(id)を参照する外部キーを持ち、他スキーマへのFKは張らない")
  void shouldReferenceReleasesInSameSchema() {
    assertThat(table()).containsPattern("REFERENCES UNDECIDED_AG\\.RELEASES ?\\( ?ID ?\\)");
    assertThat(table()).doesNotContainPattern("REFERENCES UNDECIDED_(?!AG\\.)");
  }

  @Test
  @DisplayName("同じ計画で同じ仮説名を一意にする制約（release_plan_id, hypothesis_name）を持ち、計画IDだけの一意制約は張らない（INF-AD-06 同一性、H5）")
  void shouldBeUniqueByReleasePlanAndHypothesisName() {
    assertThat(table())
        .containsPattern(
            "CONSTRAINT UK_HYPOTHESIS_VERIFICATIONS_PLAN_NAME UNIQUE ?\\(\\s*RELEASE_PLAN_ID\\s*,\\s*HYPOTHESIS_NAME\\s*\\)");
    assertThat(table()).doesNotContainPattern("UNIQUE ?\\(\\s*RELEASE_PLAN_ID\\s*\\)");
    assertThat(column("RELEASE_PLAN_ID")).doesNotContain("UNIQUE");
  }

  @Test
  @DisplayName("仮説名・仮説内容・期待結果は定数の最大文字数のVARCHAR NOT NULLで持ち、仮説内容は1000文字（UC 制約1・制約2、ADR-002）")
  void shouldDefineRequiredTextColumns() {
    assertThat(column("HYPOTHESIS_NAME"))
        .isEqualTo("VARCHAR(" + HypothesisVerification.HYPOTHESIS_NAME_MAX_LENGTH + ") NOT NULL");
    assertThat(column("HYPOTHESIS_CONTENT"))
        .isEqualTo(
            "VARCHAR(" + HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH + ") NOT NULL");
    assertThat(column("HYPOTHESIS_CONTENT")).isEqualTo("VARCHAR(1000) NOT NULL");
    assertThat(column("EXPECTED_RESULT"))
        .isEqualTo("VARCHAR(" + HypothesisVerification.EXPECTED_RESULT_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("検証結果は定数の最大文字数のVARCHARで、NULLを許す（INF-AD-06 任意）")
  void shouldDefineOptionalVerificationResult() {
    assertThat(column("VERIFICATION_RESULT"))
        .startsWith("VARCHAR(" + HypothesisVerification.VERIFICATION_RESULT_MAX_LENGTH + ")")
        .doesNotContain("NOT NULL");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はHypothesisVerificationStatusのコード値と一致する（INF-AD-06 状態、ADR-003）")
  void shouldConstrainStatusToStatusCodes() {
    // 列定義に続けて CHECK を書くと、IN の値の区切りのカンマで列定義の取り出しが切れるため、前方一致で確かめる
    assertThat(column("STATUS"))
        .startsWith("VARCHAR(" + HypothesisVerification.STATUS_MAX_LENGTH + ") NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(HypothesisVerificationStatus.values())
                .map(Enum::name)
                .toArray(String[]::new));
  }

  @Test
  @DisplayName("作成者をBIGINT NOT NULL（従業員のSnowflake ID）、作成日時・更新日時をTIMESTAMP NOT NULLで持つ（INF-AD-06 作成者・作成日時 必須、H8・H9）")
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
  @DisplayName("UC-AD-013の範囲外の任意属性（検証方法・検証期間開始・検証期間終了）の列を持たない（H6）")
  void shouldNotDefineOutOfScopeColumns() {
    assertThat(table())
        .doesNotContainPattern("(?<![A-Z_])VERIFICATION_METHOD")
        .doesNotContainPattern("(?<![A-Z_])VERIFICATION_PERIOD")
        .doesNotContainPattern("(?<![A-Z_])PERIOD_START")
        .doesNotContainPattern("(?<![A-Z_])PERIOD_END");
  }

  @Test
  @DisplayName("AG-01の既存テーブル hypotheses を変更しない（別のテーブルとして作る、H11）")
  void shouldNotAlterExistingHypothesesTable() {
    assertThat(script).doesNotContainPattern("UNDECIDED_AG\\.HYPOTHESES(?![A-Z_])");
  }
}
