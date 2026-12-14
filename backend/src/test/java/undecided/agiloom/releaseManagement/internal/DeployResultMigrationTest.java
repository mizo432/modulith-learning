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
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.DeployResultStatus;

/**
 * デプロイ結果（INF-AD-03）の Flyway マイグレーションスクリプトのテスト（UC-AD-007）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReleaseNoteMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、deploy_results を作成するスクリプトを ag フォルダから
 * 探す。桁数は DeployResult の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("デプロイ結果のマイグレーションスクリプトのテスト（UC-AD-007）")
class DeployResultMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_DEPLOY_RESULTS = "CREATE TABLE UNDECIDED_AG.DEPLOY_RESULTS (";

  /** spec780-task.md 実装方針で示された「既存の最新」にあたる、release_notes を作成したマイグレーションのバージョン。 */
  private static final long LATEST_EXISTING_VERSION = 20261214100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** deploy_results を作成するスクリプト。 */
  private Resource scriptResource;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> normalized(resource).contains(CREATE_DEPLOY_RESULTS))
            .toList();
    assertThat(candidates)
        .as("deploy_results を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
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
    int start = script.indexOf(CREATE_DEPLOY_RESULTS);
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
  @DisplayName("スクリプトのバージョンは既存の最新（V20261214100000）より後の日時で、他のスクリプトと重複しない")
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
  @DisplayName("IDを主キー、リリース計画IDをBIGINT NOT NULLで持つ（INF-AD-03 ID、INF-AD-01 と多対1）")
  void shouldDefineIdAndReleasePlanId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("RELEASE_PLAN_ID")).startsWith("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("リリース計画IDは同じモジュールのreleases(id)を参照する外部キーを持つ（同一スキーマ内のFK）")
  void shouldReferenceReleasesInSameSchema() {
    assertThat(table()).containsPattern("REFERENCES UNDECIDED_AG\\.RELEASES ?\\( ?ID ?\\)");
  }

  @Test
  @DisplayName("リリース計画IDに一意制約を張らない（INF-AD-01 と多対1: 1つの計画に複数のデプロイ結果）")
  void shouldAllowManyResultsPerReleasePlan() {
    assertThat(table()).doesNotContainPattern("UNIQUE ?\\(\\s*RELEASE_PLAN_ID\\s*\\)");
    assertThat(column("RELEASE_PLAN_ID")).doesNotContain("UNIQUE");
  }

  @Test
  @DisplayName("環境・バージョンは定数の最大文字数のVARCHAR NOT NULLで持つ（BUC-AD-03 制約1 必須）")
  void shouldDefineEnvironmentAndDeployVersionAsRequired() {
    assertThat(column("ENVIRONMENT"))
        .isEqualTo("VARCHAR(" + DeployResult.ENVIRONMENT_MAX_LENGTH + ") NOT NULL");
    assertThat(column("DEPLOY_VERSION"))
        .isEqualTo("VARCHAR(" + DeployResult.DEPLOY_VERSION_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("ロールバック手順・エラーメッセージは定数の最大文字数のVARCHARでNULLを許す（INF-AD-03 任意、ADR-002）")
  void shouldDefineOptionalTextColumnsAsNullable() {
    assertThat(column("ROLLBACK_PROCEDURE"))
        .isEqualTo("VARCHAR(" + DeployResult.ROLLBACK_PROCEDURE_MAX_LENGTH + ")");
    assertThat(column("ERROR_MESSAGE"))
        .isEqualTo("VARCHAR(" + DeployResult.ERROR_MESSAGE_MAX_LENGTH + ")");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はDeployResultStatusのコード値と一致する（INF-AD-03 状態、ADR-003）")
  void shouldConstrainStatusToDeployResultStatusCodes() {
    // 列定義に続けて CHECK を書くと、IN の値の区切りのカンマで列定義の取り出しが切れるため、前方一致で確かめる
    assertThat(column("STATUS"))
        .startsWith("VARCHAR(" + DeployResult.STATUS_MAX_LENGTH + ") NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(DeployResultStatus.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("開始日時はTIMESTAMP NOT NULL、終了日時はTIMESTAMPでNULLを許す（INF-AD-03 開始は必須・終了は任意）")
  void shouldDefineStartedAndFinishedAt() {
    assertThat(column("STARTED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("FINISHED_AT")).isEqualTo("TIMESTAMP");
  }

  @Test
  @DisplayName("実行者をBIGINT NOT NULL（従業員のSnowflake ID）、作成日時をTIMESTAMP NOT NULLで持つ（INF-AD-03 実行者・作成日時 必須）")
  void shouldDefineExecutedByAndTimestamps() {
    assertThat(column("EXECUTED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("UPDATED_AT")).startsWith("TIMESTAMP");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持ち、デプロイしたバージョン（deploy_version）と区別する")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }
}
