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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanStatus;

/**
 * リリース計画（INF-AD-01）の Flyway マイグレーションスクリプトのテスト（UC-AD-001）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReviewDecisionMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、releases を作成するスクリプトを ag フォルダから
 * 探す。桁数は ReleasePlan の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("リリース計画のマイグレーションスクリプトのテスト（UC-AD-001）")
class ReleasePlanMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_RELEASES = "CREATE TABLE UNDECIDED_AG.RELEASES (";

  /** spec774-task.md 実装内容1 で示された、既存のマイグレーションの最大バージョン。 */
  private static final long LATEST_EXISTING_VERSION = 20261212160000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** releases を作成するスクリプト。 */
  private Resource scriptResource;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> normalized(resource).contains(CREATE_RELEASES))
            .toList();
    assertThat(candidates)
        .as("releases を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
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
    int start = script.indexOf(CREATE_RELEASES);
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
  @DisplayName("スクリプトのバージョンは既存の最大（V20261212160000）より後の日時で、他のスクリプトと重複しない")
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
  @DisplayName("IDを主キー、プロダクトIDをBIGINT NOT NULLで持つ（INF-AD-01 ID、計画D7）")
  void shouldDefineIdAndProductId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("PRODUCT_ID")).isEqualTo("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("リリース名・対象バージョンは定数の最大文字数のVARCHAR NOT NULLで持つ（INF-AD-01 必須、計画D3・D4）")
  void shouldDefineNameAndTargetVersion() {
    assertThat(column("NAME")).isEqualTo("VARCHAR(" + ReleasePlan.NAME_MAX_LENGTH + ") NOT NULL");
    assertThat(column("TARGET_VERSION"))
        .isEqualTo("VARCHAR(" + ReleasePlan.TARGET_VERSION_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("計画日付はDATE NOT NULLで持つ（INF-AD-01・UC-AD-001 制約1 必須、計画D6）")
  void shouldDefinePlannedDate() {
    assertThat(column("PLANNED_DATE")).isEqualTo("DATE NOT NULL");
  }

  @Test
  @DisplayName("依存関係は定数の最大文字数のVARCHARでNULLを許す（INF-AD-01 任意、計画D5）")
  void shouldDefineDependenciesAsNullable() {
    assertThat(column("DEPENDENCIES"))
        .isEqualTo("VARCHAR(" + ReleasePlan.DEPENDENCIES_MAX_LENGTH + ")");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はReleasePlanStatusのコード値と一致する（計画D1、ADR-003）")
  void shouldConstrainStatusToReleasePlanStatusCodes() {
    assertThat(column("STATUS")).startsWith("VARCHAR(").contains("NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(ReleasePlanStatus.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("作成者をBIGINT NOT NULL、作成日時をTIMESTAMP NOT NULLで持つ（INF-AD-01 作成者・作成日時 必須、計画D8）")
  void shouldDefineCreatedByAndCreatedAt() {
    assertThat(column("CREATED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("UPDATED_AT")).startsWith("TIMESTAMP");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ（AGENTS.md 楽観ロック）")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }

  @Test
  @DisplayName("プロダクト・リリース名・対象バージョンの組に一意制約を張る（INF-AD-01 同一性・単一性、計画D9）")
  void shouldConstrainProductNameAndTargetVersionUnique() {
    assertThat(table())
        .containsPattern("UNIQUE \\(\\s*PRODUCT_ID\\s*,\\s*NAME\\s*,\\s*TARGET_VERSION\\s*\\)");
  }

  @Test
  @DisplayName("INF-AD-01にないリリースコードの列は持たない（計画D2）")
  void shouldNotDefineReleaseCode() {
    assertThat(table()).doesNotContainPattern("(?<![A-Z_])RELEASE_CODE ");
  }

  @Test
  @DisplayName("外部キーを張らない（productsは別モジュールの管理対象、計画D7）")
  void shouldNotReferenceOtherTables() {
    assertThat(script).doesNotContain("REFERENCES");
  }
}
