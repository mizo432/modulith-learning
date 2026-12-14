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
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.agiloom.releaseManagement.spi.UsageStatus;

/**
 * 利用状況（INF-AD-04）の Flyway マイグレーションスクリプトのテスト（UC-AD-009）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・一意制約は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （DeployResultMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、usages を作成するスクリプトを ag フォルダから探す。
 * 桁数は Usage の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("利用状況のマイグレーションスクリプトのテスト（UC-AD-009）")
class UsageMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_USAGES = "CREATE TABLE UNDECIDED_AG.USAGES (";

  /** 作業開始時点で ag フォルダの最新だった、deploy_results を作成したマイグレーションのバージョン。 */
  private static final long LATEST_EXISTING_VERSION = 20261215100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** usages を作成するスクリプト。 */
  private Resource scriptResource;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> normalized(resource).contains(CREATE_USAGES))
            .toList();
    assertThat(candidates)
        .as("usages を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  /** CREATE TABLE 文の本体（次の「);」まで）を返す。 */
  private String table() {
    int start = script.indexOf(CREATE_USAGES);
    return script.substring(start, script.indexOf(");", start));
  }

  /** CREATE TABLE 文のうち、指定した列の定義（列名の後ろから次のカンマまで）を返す。最初に現れた定義を列の定義とみなす。 */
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
  @DisplayName("スクリプトのバージョンは既存の最新（V20261215100000）より後の日時で、他のスクリプトと重複しない")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    String version = version(scriptResource);

    assertThat(version).matches("V\\d{14}");
    assertThat(Long.parseLong(version.substring(1))).isGreaterThan(LATEST_EXISTING_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> version(resource).equals(version))
                .map(Resource::getFilename)
                .toList())
        .containsExactly(scriptResource.getFilename());
  }

  @Test
  @DisplayName("IDをBIGINTの主キーで持つ（INF-AD-04 ID、Snowflake ID）")
  void shouldDefineId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
  }

  @Test
  @DisplayName("機能名は定数の最大文字数のVARCHAR NOT NULLで持つ（INF-AD-04 機能名 必須、ADR-002）")
  void shouldDefineFeatureNameAsRequired() {
    assertThat(column("FEATURE_NAME"))
        .isEqualTo("VARCHAR(" + Usage.FEATURE_NAME_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("測定期間開始・測定期間終了はDATE NOT NULLで持つ（INF-AD-04 Date 必須）")
  void shouldDefinePeriodAsRequiredDates() {
    assertThat(column("PERIOD_START")).isEqualTo("DATE NOT NULL");
    assertThat(column("PERIOD_END")).isEqualTo("DATE NOT NULL");
  }

  @Test
  @DisplayName("利用頻度・アクティブユーザー数は整数型でNULLを許す（INF-AD-04 Integer 任意）")
  void shouldDefineOptionalCounts() {
    assertThat(column("USAGE_COUNT")).matches("INT(EGER)?");
    assertThat(column("ACTIVE_USER_COUNT")).matches("INT(EGER)?");
  }

  @Test
  @DisplayName("アクセス傾向は定数の最大文字数のVARCHARでNULLを許す（INF-AD-04 任意、ADR-002）")
  void shouldDefineOptionalAccessTrend() {
    assertThat(column("ACCESS_TREND"))
        .isEqualTo("VARCHAR(" + Usage.ACCESS_TREND_MAX_LENGTH + ")");
  }

  @Test
  @DisplayName("平均利用時間は倍精度の浮動小数点型でNULLを許す（INF-AD-04 Double 任意）")
  void shouldDefineOptionalAverageUsageMinutes() {
    assertThat(column("AVERAGE_USAGE_MINUTES")).matches("DOUBLE PRECISION|FLOAT8");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はUsageStatusのコード値と一致する（INF-AD-04 状態遷移、ADR-003）")
  void shouldConstrainStatusToUsageStatusCodes() {
    // 列定義に続けて CHECK を書くと、IN の値の区切りのカンマで列定義の取り出しが切れるため、前方一致で確かめる
    assertThat(column("STATUS")).startsWith("VARCHAR(" + Usage.STATUS_MAX_LENGTH + ") NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(UsageStatus.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("機能名・測定期間開始・測定期間終了の組に一意制約を張る（INF-AD-04 単一性・同一性）")
  void shouldBeUniquePerFeatureAndPeriod() {
    assertThat(table())
        .containsPattern("UNIQUE ?\\(\\s*FEATURE_NAME\\s*,\\s*PERIOD_START\\s*,\\s*PERIOD_END\\s*\\)");
  }

  @Test
  @DisplayName("機能名だけに一意制約を張らない（同じ機能の別の測定期間は登録できる）")
  void shouldNotBeUniquePerFeatureOnly() {
    assertThat(table()).doesNotContainPattern("UNIQUE ?\\(\\s*FEATURE_NAME\\s*\\)");
    assertThat(column("FEATURE_NAME")).doesNotContain("UNIQUE");
  }

  @Test
  @DisplayName("作成日時はTIMESTAMP NOT NULL、更新日時はTIMESTAMPでNULLを許す（INF-AD-04 作成日時 必須・更新日時 任意）")
  void shouldDefineTimestamps() {
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("UPDATED_AT")).isEqualTo("TIMESTAMP");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }
}
