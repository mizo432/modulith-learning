package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ソース管理リポジトリ設定の保存（UC-BL-025、#1131）")
class SaveSourceControlRepositorySettingCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1131100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1131101L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1131102L);
  private static final SnowflakeId SETTING_ID = SnowflakeId.of(1131103L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 15, 0);

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private SourceControlRepositorySettingRepository settingRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  private SaveSourceControlRepositorySettingCommandService service;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(Instant.from(NOW.atZone(ZONE)), ZONE);
    service =
        new SaveSourceControlRepositorySettingCommandService(
            scrumTeamSubsetRepository, settingRepository, snowflakeIdGenerator, clock);
    when(scrumTeamSubsetRepository.findById(TEAM_ID))
        .thenReturn(
            Optional.of(
                ScrumTeamSubset.builder()
                    .id(TEAM_ID)
                    .name("テストチーム")
                    .memberEmployeeIds(List.of(MEMBER_ID))
                    .updatedAt(NOW)
                    .build()));
  }

  private SaveSourceControlRepositorySettingCommand command(
      String owner, String repository, String accessToken, SnowflakeId actor) {
    return SaveSourceControlRepositorySettingCommand.builder()
        .scrumTeamId(TEAM_ID)
        .owner(owner)
        .repository(repository)
        .accessToken(accessToken)
        .actorEmployeeId(actor)
        .build();
  }

  private SourceControlRepositorySetting existingSetting() {
    return SourceControlRepositorySetting.builder()
        .id(SETTING_ID)
        .scrumTeamId(TEAM_ID)
        .owner("old-owner")
        .repository("old-repo")
        .accessToken("old-token")
        .createdAt(NOW.minusDays(1))
        .updatedAt(NOW.minusDays(1))
        .build();
  }

  @Test
  @DisplayName("設定を初めて保存したとき、設定が作成され owner と repository が返る")
  void shouldCreateSetting() {
    when(settingRepository.findByScrumTeamId(TEAM_ID)).thenReturn(Optional.empty());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(SETTING_ID);
    when(settingRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

    SourceControlRepositorySettingResponse response =
        service.execute(command("mizo432", "modulith-learning", "token-1", MEMBER_ID));

    assertThat(response.getScrumTeamId()).isEqualTo(TEAM_ID);
    assertThat(response.getOwner()).isEqualTo("mizo432");
    assertThat(response.getRepository()).isEqualTo("modulith-learning");
    assertThat(response.isTokenConfigured()).isTrue();
    ArgumentCaptor<SourceControlRepositorySetting> captor =
        ArgumentCaptor.forClass(SourceControlRepositorySetting.class);
    verify(settingRepository).save(captor.capture());
    assertThat(captor.getValue().getId()).isEqualTo(SETTING_ID);
    assertThat(captor.getValue().getAccessToken()).isEqualTo("token-1");
    assertThat(captor.getValue().getCreatedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("設定を更新したとき、owner と repository が新しい値になる")
  void shouldUpdateSetting() {
    SourceControlRepositorySetting existing = existingSetting();
    when(settingRepository.findByScrumTeamId(TEAM_ID)).thenReturn(Optional.of(existing));
    when(settingRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

    SourceControlRepositorySettingResponse response =
        service.execute(command("new-owner", "new-repo", "old-token", MEMBER_ID));

    assertThat(response.getOwner()).isEqualTo("new-owner");
    assertThat(response.getRepository()).isEqualTo("new-repo");
    assertThat(existing.getUpdatedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("更新時にトークンを省略したとき、既存のトークンが保持される")
  void shouldKeepTokenWhenOmitted() {
    SourceControlRepositorySetting existing = existingSetting();
    when(settingRepository.findByScrumTeamId(TEAM_ID)).thenReturn(Optional.of(existing));
    when(settingRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

    SourceControlRepositorySettingResponse response =
        service.execute(command("new-owner", "new-repo", null, MEMBER_ID));

    assertThat(existing.getAccessToken()).isEqualTo("old-token");
    assertThat(response.isTokenConfigured()).isTrue();
  }

  @Test
  @DisplayName("更新時にトークンを指定したとき、トークンが差し替わる")
  void shouldReplaceTokenWhenGiven() {
    SourceControlRepositorySetting existing = existingSetting();
    when(settingRepository.findByScrumTeamId(TEAM_ID)).thenReturn(Optional.of(existing));
    when(settingRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

    service.execute(command("new-owner", "new-repo", "new-token", MEMBER_ID));

    assertThat(existing.getAccessToken()).isEqualTo("new-token");
  }

  @Test
  @DisplayName("チームが存在しないとき、設定の保存は例外となる")
  void shouldFailWhenTeamNotFound() {
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command("o", "r", null, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("チームメンバーでないとき、設定の保存は権限例外となる")
  void shouldFailWhenNotTeamMember() {
    assertThatThrownBy(() -> service.execute(command("o", "r", null, OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }

  @Test
  @DisplayName("owner が空白のとき、設定の保存は例外となる")
  void shouldFailWhenOwnerBlank() {
    assertThatThrownBy(() -> service.execute(command(" ", "r", null, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("owner が100文字を超えるとき、設定の保存は例外となる")
  void shouldFailWhenOwnerTooLong() {
    assertThatThrownBy(() -> service.execute(command("o".repeat(101), "r", null, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("repository が空白のとき、設定の保存は例外となる")
  void shouldFailWhenRepositoryBlank() {
    assertThatThrownBy(() -> service.execute(command("o", "", null, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("トークンが512文字を超えるとき、設定の保存は例外となる")
  void shouldFailWhenTokenTooLong() {
    assertThatThrownBy(() -> service.execute(command("o", "r", "t".repeat(513), MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
