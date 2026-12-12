package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;

/**
 * Sprint Scope Change（UC-SP-024）の Flyway マイグレーションスクリプトのテスト。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK 制約・FK・DEFAULT は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReviewFeedbackClassificationMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、sprint_scope_changes を作成する
 * スクリプトを ag フォルダから探す。
 */
@Tag("small")
@DisplayName("Sprint Scope Changeのマイグレーションスクリプトのテスト（UC-SP-024）")
class SprintScopeChangeMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE = "CREATE TABLE UNDECIDED_AG.SPRINT_SCOPE_CHANGES";

  private Resource[] resources;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  /** スクリプトのファイル名。 */
  private String filename;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources).filter(resource -> normalized(resource).contains(CREATE_TABLE)).toList();
    assertThat(candidates)
        .as("sprint_scope_changes を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    script = normalized(candidates.get(0));
    filename = Objects.requireNonNull(candidates.get(0).getFilename());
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

  private static String version(String name) {
    return name.substring(0, name.indexOf("__"));
  }

  @Test
  @DisplayName("スクリプトの版番号は ag フォルダの他のスクリプトと重複しない")
  void shouldHaveUniqueVersion() {
    List<String> others =
        Arrays.stream(resources)
            .map(Resource::getFilename)
            .filter(Objects::nonNull)
            .filter(name -> !name.equals(filename))
            .map(SprintScopeChangeMigrationTest::version)
            .toList();
    assertThat(others).doesNotContain(version(filename));
  }

  @Test
  @DisplayName("主キー・対象Sprint・記録者・記録日時の列を、Snowflake IDのBIGINTとTIMESTAMPで必須として定義する")
  void shouldDefineRequiredColumns() {
    assertThat(script)
        .contains(" ID BIGINT NOT NULL PRIMARY KEY")
        .contains(" SPRINT_ID BIGINT NOT NULL")
        .contains(" CHANGED_BY BIGINT NOT NULL")
        .contains(" CHANGED_AT TIMESTAMP NOT NULL")
        .contains(" CREATED_AT TIMESTAMP NOT NULL")
        .contains(" UPDATED_AT TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("対象タスクの列は必須で、同じスキーマのtasksへFKを張る")
  void shouldReferenceTasks() {
    assertThat(script)
        .contains(" TASK_ID BIGINT NOT NULL")
        .containsPattern("REFERENCES UNDECIDED_AG\\.TASKS ?\\(ID\\)");
  }

  @Test
  @DisplayName("変更種別の列は区分値の最大文字数（SprintScopeChange.CHANGE_TYPE_MAX_LENGTH）の必須VARCHARで定義する（ADR-002）")
  void shouldDefineChangeTypeColumnWithMaxLength() {
    assertThat(script)
        .contains(
            " CHANGE_TYPE VARCHAR(" + SprintScopeChange.CHANGE_TYPE_MAX_LENGTH + ") NOT NULL");
  }

  @Test
  @DisplayName("変更種別のCHECK制約はScopeChangeTypeのコード値（ADD・REMOVE）だけを許可する（ADR-003）")
  void shouldConstrainChangeTypeToEnumCodes() {
    assertThat(script).containsPattern("CHECK ?\\(").contains("CHANGE_TYPE IN (");
    int start = script.indexOf("CHANGE_TYPE IN (") + "CHANGE_TYPE IN (".length();
    List<String> allowed =
        Arrays.stream(script.substring(start, script.indexOf(')', start)).split(","))
            .map(String::strip)
            .toList();
    // 許可する値はコード値だけで、日本語ラベルや要求にない UPDATE を含まない
    assertThat(allowed)
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(ScopeChangeType.values()).map(type -> "'" + type.name() + "'").toList());
  }

  @Test
  @DisplayName("理由の列は最大文字数（SprintScopeChange.REASON_MAX_LENGTH）のVARCHARで、NULLを許可する（理由は任意、ADR-002）")
  void shouldDefineOptionalReasonColumn() {
    String reasonColumn = " REASON VARCHAR(" + SprintScopeChange.REASON_MAX_LENGTH + ")";
    assertThat(script).contains(reasonColumn).doesNotContain(reasonColumn + " NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で定義する（項目辞書の共通項目 version）")
  void shouldDefineVersionColumn() {
    assertThat(script).contains(" VERSION BIGINT NOT NULL DEFAULT 0");
  }
}
