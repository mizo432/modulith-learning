package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ソース管理リポジトリ設定の取得（UC-BL-025、#1131）")
class SourceControlRepositorySettingQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1131200L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1131201L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1131202L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 15, 0);

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private SourceControlRepositorySettingRepository settingRepository;

  private SourceControlRepositorySettingQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new SourceControlRepositorySettingQueryService(
            scrumTeamSubsetRepository, settingRepository);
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

  @Test
  @DisplayName("設定を取得したとき、トークン自体は含まれず設定済みフラグだけが返る")
  void shouldReturnSettingWithoutToken() {
    when(settingRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(
            Optional.of(
                SourceControlRepositorySetting.builder()
                    .id(SnowflakeId.of(1131203L))
                    .scrumTeamId(TEAM_ID)
                    .owner("mizo432")
                    .repository("modulith-learning")
                    .accessToken("secret-token")
                    .createdAt(NOW)
                    .updatedAt(NOW)
                    .build()));

    SourceControlRepositorySettingResponse response = service.getSetting(TEAM_ID, MEMBER_ID);

    assertThat(response.getOwner()).isEqualTo("mizo432");
    assertThat(response.getRepository()).isEqualTo("modulith-learning");
    assertThat(response.isTokenConfigured()).isTrue();
  }

  @Test
  @DisplayName("設定が無いチームの設定を取得したとき、未設定として返る")
  void shouldReturnNotConfigured() {
    when(settingRepository.findByScrumTeamId(TEAM_ID)).thenReturn(Optional.empty());

    SourceControlRepositorySettingResponse response = service.getSetting(TEAM_ID, MEMBER_ID);

    assertThat(response.getScrumTeamId()).isEqualTo(TEAM_ID);
    assertThat(response.getOwner()).isNull();
    assertThat(response.getRepository()).isNull();
    assertThat(response.isTokenConfigured()).isFalse();
  }

  @Test
  @DisplayName("チームメンバーでないとき、設定の取得は権限例外となる")
  void shouldFailWhenNotTeamMember() {
    assertThatThrownBy(() -> service.getSetting(TEAM_ID, OUTSIDER_ID))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }

  @Test
  @DisplayName("チームが存在しないとき、設定の取得は例外となる")
  void shouldFailWhenTeamNotFound() {
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getSetting(TEAM_ID, MEMBER_ID))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
