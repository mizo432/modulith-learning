package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("スクラムチームの構成（ReviewScrumTeam）の開発者判定の単体テスト（UC-SR-003 制約2、UC-SR-006 関連アクター ACT-04）")
class ReviewScrumTeamTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(8999L);

  /** PO・SM もメンバーとして登録されているチーム。 */
  private static final ReviewScrumTeam TEAM_WITH_PO_SM_AS_MEMBERS =
      new ReviewScrumTeam(TEAM_ID, PO_ID, SM_ID, List.of(PO_ID, SM_ID, DEVELOPER_ID));

  @Test
  @DisplayName("PO・SMでないメンバーは開発者である")
  void memberOtherThanPoAndSmIsDeveloper() {
    assertThat(TEAM_WITH_PO_SM_AS_MEMBERS.isDeveloper(DEVELOPER_ID)).isTrue();
  }

  @Test
  @DisplayName("POはメンバー一覧に含まれていても開発者ではない")
  void productOwnerListedAsMemberIsNotDeveloper() {
    assertThat(TEAM_WITH_PO_SM_AS_MEMBERS.isDeveloper(PO_ID)).isFalse();
  }

  @Test
  @DisplayName("SMはメンバー一覧に含まれていても開発者ではない")
  void scrumMasterListedAsMemberIsNotDeveloper() {
    assertThat(TEAM_WITH_PO_SM_AS_MEMBERS.isDeveloper(SM_ID)).isFalse();
  }

  @Test
  @DisplayName("メンバー一覧に含まれない人は開発者ではない")
  void outsiderIsNotDeveloper() {
    assertThat(TEAM_WITH_PO_SM_AS_MEMBERS.isDeveloper(OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("メンバー一覧に含まれないPOは開発者ではない")
  void productOwnerNotListedAsMemberIsNotDeveloper() {
    ReviewScrumTeam team = new ReviewScrumTeam(TEAM_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID));

    assertThat(team.isDeveloper(PO_ID)).isFalse();
  }

  @Test
  @DisplayName("PO・SMが割り当てられていないチームでも、メンバーは開発者である")
  void memberOfTeamWithoutPoAndSmIsDeveloper() {
    ReviewScrumTeam team = new ReviewScrumTeam(TEAM_ID, null, null, List.of(DEVELOPER_ID));

    assertThat(team.isDeveloper(DEVELOPER_ID)).isTrue();
  }
}
