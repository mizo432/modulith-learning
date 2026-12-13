package undecided.agiloom.productDiscovery.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("ScrumTeamのテスト")
class ScrumTeamTest {

  private ScrumTeam createScrumTeam() {
    return ScrumTeam.builder()
        .id(SnowflakeId.of(1L))
        .name("Test Team")
        .businessDomain("Test Domain")
        .poEmployeeId(SnowflakeId.of(100L))
        .poName("Test PO")
        .smEmployeeId(SnowflakeId.of(200L))
        .smName("Test SM")
        .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
  }

  @Nested
  @DisplayName("ビルダーのテスト")
  class BuilderTest {

    @Test
    @DisplayName("ビルダーでインスタンスが作成される")
    void shouldCreateInstanceWithBuilder() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThat(scrumTeam).isNotNull();
      assertThat(scrumTeam.getName()).isEqualTo("Test Team");
      assertThat(scrumTeam.getBusinessDomain()).isEqualTo("Test Domain");
      assertThat(scrumTeam.getPoEmployeeId()).isNotNull();
      assertThat(scrumTeam.getPoName()).isEqualTo("Test PO");
      assertThat(scrumTeam.getCreatedAt()).isNotNull();
      assertThat(scrumTeam.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("createdAtとupdatedAtが自動設定される")
    void shouldSetCreatedAtAndUpdatedAt() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThat(scrumTeam.getCreatedAt()).isNotNull();
      assertThat(scrumTeam.getUpdatedAt()).isNotNull();
    }
  }

  @Nested
  @DisplayName("updateメソッドのテスト")
  class UpdateMethodTest {

    @Test
    @DisplayName("チーム名が更新される")
    void shouldUpdateName() {
      ScrumTeam scrumTeam = createScrumTeam();

      scrumTeam.update("New Team Name", null, null, null, null, null, LocalDateTime.now());

      assertThat(scrumTeam.getName()).isEqualTo("New Team Name");
      assertThat(scrumTeam.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("事業領域が更新される")
    void shouldUpdateBusinessDomain() {
      ScrumTeam scrumTeam = createScrumTeam();

      scrumTeam.update(null, "New Domain", null, null, null, null, LocalDateTime.now());

      assertThat(scrumTeam.getBusinessDomain()).isEqualTo("New Domain");
    }

    @Test
    @DisplayName("POの従業員IDが更新される")
    void shouldUpdatePoEmployeeId() {
      ScrumTeam scrumTeam = createScrumTeam();
      SnowflakeId newPoId = SnowflakeId.of(300L);

      scrumTeam.update(null, null, newPoId, null, null, null, LocalDateTime.now());

      assertThat(scrumTeam.getPoEmployeeId()).isEqualTo(newPoId);
    }

    @Test
    @DisplayName("POの名前が更新される")
    void shouldUpdatePoName() {
      ScrumTeam scrumTeam = createScrumTeam();

      scrumTeam.update(null, null, null, "New PO Name", null, null, LocalDateTime.now());

      assertThat(scrumTeam.getPoName()).isEqualTo("New PO Name");
    }

    @Test
    @DisplayName("SMの従業員IDが更新される")
    void shouldUpdateSmEmployeeId() {
      ScrumTeam scrumTeam = createScrumTeam();
      SnowflakeId newSmId = SnowflakeId.of(400L);

      scrumTeam.update(null, null, null, null, newSmId, null, LocalDateTime.now());

      assertThat(scrumTeam.getSmEmployeeId()).isEqualTo(newSmId);
    }

    @Test
    @DisplayName("SMの名前が更新される")
    void shouldUpdateSmName() {
      ScrumTeam scrumTeam = createScrumTeam();

      scrumTeam.update(null, null, null, null, null, "New SM Name", LocalDateTime.now());

      assertThat(scrumTeam.getSmName()).isEqualTo("New SM Name");
    }

    @Test
    @DisplayName("複数のフィールドが一度に更新される")
    void shouldUpdateMultipleFields() {
      ScrumTeam scrumTeam = createScrumTeam();
      SnowflakeId newPoId = SnowflakeId.of(300L);
      SnowflakeId newSmId = SnowflakeId.of(400L);

      scrumTeam.update("New Team Name", "New Domain", newPoId, "New PO Name", newSmId, "New SM Name", LocalDateTime.now());

      assertThat(scrumTeam.getName()).isEqualTo("New Team Name");
      assertThat(scrumTeam.getBusinessDomain()).isEqualTo("New Domain");
      assertThat(scrumTeam.getPoEmployeeId()).isEqualTo(newPoId);
      assertThat(scrumTeam.getPoName()).isEqualTo("New PO Name");
      assertThat(scrumTeam.getSmEmployeeId()).isEqualTo(newSmId);
      assertThat(scrumTeam.getSmName()).isEqualTo("New SM Name");
    }

    @Test
    @DisplayName("updatedAtが更新される")
    void shouldUpdateUpdatedAt() {
      ScrumTeam scrumTeam = createScrumTeam();
      LocalDateTime originalUpdatedAt = scrumTeam.getUpdatedAt();

      scrumTeam.update("New Team Name", null, null, null, null, null, LocalDateTime.now());

      assertThat(scrumTeam.getUpdatedAt()).isNotEqualTo(originalUpdatedAt);
    }

    @Test
    @DisplayName("nullフィールドは変更されない")
    void shouldNotChangeNullFields() {
      ScrumTeam scrumTeam = createScrumTeam();
      String originalName = scrumTeam.getName();
      String originalDomain = scrumTeam.getBusinessDomain();

      scrumTeam.update(null, null, null, null, null, null, LocalDateTime.now());

      assertThat(scrumTeam.getName()).isEqualTo(originalName);
      assertThat(scrumTeam.getBusinessDomain()).isEqualTo(originalDomain);
    }

    @Test
    @DisplayName("空文字列のチーム名の場合、例外がスローされる")
    void shouldThrowExceptionWhenNameIsEmpty() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThatThrownBy(() -> scrumTeam.update("", null, null, null, null, null, LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("must not be empty");
    }

    @Test
    @DisplayName("空文字列の事業領域の場合、例外がスローされる")
    void shouldThrowExceptionWhenBusinessDomainIsEmpty() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThatThrownBy(() -> scrumTeam.update(null, "", null, null, null, null, LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("must not be empty");
    }
  }

  @Nested
  @DisplayName("assignPoメソッドのテスト")
  class AssignPoTest {

    @Test
    @DisplayName("POが割り当てられる")
    void shouldAssignPo() {
      ScrumTeam scrumTeam =
          ScrumTeam.builder()
              .id(SnowflakeId.of(1L))
              .name("Test Team")
              .businessDomain("Test Domain")
              .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();

      SnowflakeId poId = SnowflakeId.of(100L);
      scrumTeam.assignPo(poId, "New PO", LocalDateTime.now());

      assertThat(scrumTeam.getPoEmployeeId()).isEqualTo(poId);
      assertThat(scrumTeam.getPoName()).isEqualTo("New PO");
    }

    @Test
    @DisplayName("poEmployeeIdがnullの場合、例外がスローされる")
    void shouldThrowExceptionWhenPoEmployeeIdIsNull() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThatThrownBy(() -> scrumTeam.assignPo(null, "New PO", LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("poEmployeeId must not be null");
    }

    @Test
    @DisplayName("poNameがnullの場合、例外がスローされる")
    void shouldThrowExceptionWhenPoNameIsNull() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThatThrownBy(() -> scrumTeam.assignPo(SnowflakeId.of(100L), null, LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("poName must not be null");
    }
  }

  @Nested
  @DisplayName("unassignPoメソッドのテスト")
  class UnassignPoTest {

    @Test
    @DisplayName("POの割り当てが解除される")
    void shouldUnassignPo() {
      ScrumTeam scrumTeam = createScrumTeam();

      scrumTeam.unassignPo(LocalDateTime.now());

      assertThat(scrumTeam.getPoEmployeeId()).isNull();
      assertThat(scrumTeam.getPoName()).isNull();
    }
  }

  @Nested
  @DisplayName("assignSmメソッドのテスト")
  class AssignSmTest {

    @Test
    @DisplayName("SMが割り当てられる")
    void shouldAssignSm() {
      ScrumTeam scrumTeam =
          ScrumTeam.builder()
              .id(SnowflakeId.of(1L))
              .name("Test Team")
              .businessDomain("Test Domain")
              .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();

      SnowflakeId smId = SnowflakeId.of(200L);
      scrumTeam.assignSm(smId, "New SM", LocalDateTime.now());

      assertThat(scrumTeam.getSmEmployeeId()).isEqualTo(smId);
      assertThat(scrumTeam.getSmName()).isEqualTo("New SM");
    }

    @Test
    @DisplayName("smEmployeeIdがnullの場合、例外がスローされる")
    void shouldThrowExceptionWhenSmEmployeeIdIsNull() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThatThrownBy(() -> scrumTeam.assignSm(null, "New SM", LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("smEmployeeId must not be null");
    }

    @Test
    @DisplayName("smNameがnullの場合、例外がスローされる")
    void shouldThrowExceptionWhenSmNameIsNull() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThatThrownBy(() -> scrumTeam.assignSm(SnowflakeId.of(200L), null, LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("smName must not be null");
    }
  }

  @Nested
  @DisplayName("unassignSmメソッドのテスト")
  class UnassignSmTest {

    @Test
    @DisplayName("SMの割り当てが解除される")
    void shouldUnassignSm() {
      ScrumTeam scrumTeam = createScrumTeam();

      scrumTeam.unassignSm(LocalDateTime.now());

      assertThat(scrumTeam.getSmEmployeeId()).isNull();
      assertThat(scrumTeam.getSmName()).isNull();
    }
  }

  @Nested
  @DisplayName("setMemberEmployeeIdsメソッドのテスト")
  class SetMemberEmployeeIdsTest {

    @Test
    @DisplayName("有効なIDリストを渡したとき、memberEmployeeIdsが設定される")
    void shouldSetMemberEmployeeIds() {
      ScrumTeam scrumTeam = createScrumTeam();
      SnowflakeId member1 = SnowflakeId.of(300L);
      SnowflakeId member2 = SnowflakeId.of(400L);
      List<SnowflakeId> memberIds = List.of(member1, member2);

      scrumTeam.setMemberEmployeeIds(memberIds, LocalDateTime.now());

      assertThat(scrumTeam.getMemberEmployeeIds()).containsExactly(member1, member2);
    }

    @Test
    @DisplayName("nullを渡したとき、IllegalArgumentExceptionがスローされる")
    void shouldThrowExceptionWhenNull() {
      ScrumTeam scrumTeam = createScrumTeam();

      assertThatThrownBy(() -> scrumTeam.setMemberEmployeeIds(null, LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("must not be null");
    }

    @Test
    @DisplayName("空リストを渡したとき、memberEmployeeIdsが空リストになる")
    void shouldSetEmptyList() {
      ScrumTeam scrumTeam = createScrumTeam();
      scrumTeam.setMemberEmployeeIds(List.of(SnowflakeId.of(300L)), LocalDateTime.now());

      scrumTeam.setMemberEmployeeIds(List.of(), LocalDateTime.now());

      assertThat(scrumTeam.getMemberEmployeeIds()).isEmpty();
    }

    @Test
    @DisplayName("呼び出したとき、updatedAtが更新される")
    void shouldUpdateUpdatedAt() {
      ScrumTeam scrumTeam = createScrumTeam();
      LocalDateTime originalUpdatedAt = scrumTeam.getUpdatedAt();

      scrumTeam.setMemberEmployeeIds(List.of(SnowflakeId.of(300L)), LocalDateTime.now());

      assertThat(scrumTeam.getUpdatedAt()).isNotEqualTo(originalUpdatedAt);
    }

    @Test
    @DisplayName("渡したリストを変更しても、内部リストに影響しない（防御的コピー）")
    void shouldNotBeAffectedByExternalModification() {
      ScrumTeam scrumTeam = createScrumTeam();
      List<SnowflakeId> memberIds = new ArrayList<>(List.of(SnowflakeId.of(300L)));

      scrumTeam.setMemberEmployeeIds(memberIds, LocalDateTime.now());

      memberIds.add(SnowflakeId.of(400L));

      assertThat(scrumTeam.getMemberEmployeeIds()).hasSize(1);
    }

    @Test
    @DisplayName("リストにnull要素が含まれる場合、IllegalArgumentExceptionがスローされる")
    void shouldThrowExceptionWhenListContainsNullElement() {
      ScrumTeam scrumTeam = createScrumTeam();

      @SuppressWarnings("unchecked")
      List<SnowflakeId> idsWithNull = Arrays.asList(SnowflakeId.of(1001L), null, SnowflakeId.of(1003L));

      assertThatThrownBy(() -> scrumTeam.setMemberEmployeeIds(idsWithNull, LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("must not be null");
    }

    @Test
    @DisplayName("リストにEMPTY要素が含まれる場合、IllegalArgumentExceptionがスローされる")
    void shouldThrowExceptionWhenListContainsEmptyElement() {
      ScrumTeam scrumTeam = createScrumTeam();

      List<SnowflakeId> idsWithEmpty = List.of(SnowflakeId.of(1001L), SnowflakeId.EMPTY, SnowflakeId.of(1003L));

      assertThatThrownBy(() -> scrumTeam.setMemberEmployeeIds(idsWithEmpty, LocalDateTime.now()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("must not be empty");
    }

    @Test
    @DisplayName("正常なSnowflakeIdリストが受け付けられる")
    void shouldAcceptValidMemberEmployeeIds() {
      ScrumTeam scrumTeam = createScrumTeam();
      List<SnowflakeId> validIds = List.of(SnowflakeId.of(1001L), SnowflakeId.of(1002L), SnowflakeId.of(1003L));

      scrumTeam.setMemberEmployeeIds(validIds, LocalDateTime.now());

      assertThat(scrumTeam.getMemberEmployeeIds()).hasSize(3);
      assertThat(scrumTeam.getMemberEmployeeIds())
          .containsExactly(SnowflakeId.of(1001L), SnowflakeId.of(1002L), SnowflakeId.of(1003L));
    }
  }

  /**
   * 役割の判定（Tidy First T1。ScrumTeamRoleCheckImpl と ReleasePlanningRoleCheckImpl が同じ判定を使う）。
   *
   * <p>PO（従業員ID 100）・SM（従業員ID 200）は createScrumTeam で設定し、メンバーリストは各テストで指定する。
   */
  @Nested
  @DisplayName("役割判定のテスト")
  class RoleTest {

    private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
    private static final SnowflakeId SM_ID = SnowflakeId.of(200L);
    private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
    private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);

    private ScrumTeam teamWithMembers(List<SnowflakeId> memberIds) {
      ScrumTeam scrumTeam = createScrumTeam();
      scrumTeam.setMemberEmployeeIds(memberIds, LocalDateTime.now());
      return scrumTeam;
    }

    @Test
    @DisplayName("isProductOwnerはPOの従業員IDだけでtrueを返す")
    void isProductOwnerShouldMatchOnlyProductOwner() {
      ScrumTeam scrumTeam = teamWithMembers(List.of(PO_ID, SM_ID, MEMBER_ID));

      assertThat(scrumTeam.isProductOwner(PO_ID)).isTrue();
      assertThat(scrumTeam.isProductOwner(SM_ID)).isFalse();
      assertThat(scrumTeam.isProductOwner(MEMBER_ID)).isFalse();
    }

    @Test
    @DisplayName("POが未設定のとき、isProductOwnerは元のPOの従業員IDでもfalseを返す")
    void isProductOwnerShouldBeFalseWhenUnassigned() {
      ScrumTeam scrumTeam = teamWithMembers(List.of(PO_ID));
      scrumTeam.unassignPo(LocalDateTime.now());

      assertThat(scrumTeam.isProductOwner(PO_ID)).isFalse();
    }

    @Test
    @DisplayName("isScrumMasterはSMの従業員IDだけでtrueを返す")
    void isScrumMasterShouldMatchOnlyScrumMaster() {
      ScrumTeam scrumTeam = teamWithMembers(List.of(PO_ID, SM_ID, MEMBER_ID));

      assertThat(scrumTeam.isScrumMaster(SM_ID)).isTrue();
      assertThat(scrumTeam.isScrumMaster(PO_ID)).isFalse();
      assertThat(scrumTeam.isScrumMaster(MEMBER_ID)).isFalse();
    }

    @Test
    @DisplayName("SMが未設定のとき、isScrumMasterは元のSMの従業員IDでもfalseを返す")
    void isScrumMasterShouldBeFalseWhenUnassigned() {
      ScrumTeam scrumTeam = teamWithMembers(List.of(SM_ID));
      scrumTeam.unassignSm(LocalDateTime.now());

      assertThat(scrumTeam.isScrumMaster(SM_ID)).isFalse();
    }

    @Test
    @DisplayName("hasMemberはメンバーリストに含まれる従業員だけでtrueを返す")
    void hasMemberShouldMatchMemberList() {
      ScrumTeam scrumTeam = teamWithMembers(List.of(MEMBER_ID));

      assertThat(scrumTeam.hasMember(MEMBER_ID)).isTrue();
      assertThat(scrumTeam.hasMember(OUTSIDER_ID)).isFalse();
    }

    @Test
    @DisplayName("hasMemberはメンバーリストだけで判定し、リストにないPO・SMはfalseを返す（PO・SMの判定は別メソッド）")
    void hasMemberShouldNotIncludeProductOwnerOrScrumMasterOutsideList() {
      ScrumTeam scrumTeam = teamWithMembers(List.of(MEMBER_ID));

      assertThat(scrumTeam.hasMember(PO_ID)).isFalse();
      assertThat(scrumTeam.hasMember(SM_ID)).isFalse();
    }
  }
}
