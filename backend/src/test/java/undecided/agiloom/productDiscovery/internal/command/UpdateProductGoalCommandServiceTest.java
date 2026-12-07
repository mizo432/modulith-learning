package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.agiloom.productDiscovery.spi.ProductGoalUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateProductGoalCommandServiceのテスト")
class UpdateProductGoalCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 7, 19, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);
  private static final LocalDate START_DATE = LocalDate.of(2027, 4, 1);
  private static final LocalDate END_DATE = LocalDate.of(2027, 6, 30);

  @Mock private ProductGoalRepository productGoalRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateProductGoalCommandService service;
  private SnowflakeId goalId;
  private SnowflakeId visionId;

  @BeforeEach
  void setUp() {
    goalId = SnowflakeId.of(901L);
    visionId = SnowflakeId.of(900L);
    service = new UpdateProductGoalCommandService(productGoalRepository, eventPublisher, FIXED_CLOCK);
  }

  private ProductGoal existingGoal(ProductGoalStatus status) {
    return ProductGoal.builder()
        .id(goalId)
        .productVisionId(visionId)
        .title("旧目標名")
        .description("旧目標説明")
        .startDate(LocalDate.of(2027, 1, 1))
        .endDate(LocalDate.of(2027, 3, 31))
        .status(status)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .build();
  }

  private UpdateProductGoalCommand.UpdateProductGoalCommandBuilder baseCommand() {
    return UpdateProductGoalCommand.builder()
        .productGoalId(goalId)
        .title("新目標名")
        .description("新目標説明")
        .startDate(START_DATE)
        .endDate(END_DATE)
        .status(ProductGoalStatus.IN_PROGRESS);
  }

  private ProductGoal stubFound(ProductGoalStatus status) {
    ProductGoal goal = existingGoal(status);
    when(productGoalRepository.findById(goalId)).thenReturn(Optional.of(goal));
    return goal;
  }

  private void stubSave() {
    when(productGoalRepository.save(any(ProductGoal.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("Product Goalを更新したとき、全項目が更新され作成日時とProduct Visionは変わらない")
  void shouldUpdateAllFields() {
    stubFound(ProductGoalStatus.IN_PROGRESS);
    stubSave();

    SnowflakeId result = service.execute(baseCommand().build());

    assertThat(result).isEqualTo(goalId);
    ArgumentCaptor<ProductGoal> captor = ArgumentCaptor.forClass(ProductGoal.class);
    verify(productGoalRepository).save(captor.capture());
    ProductGoal saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(goalId);
    assertThat(saved.getProductVisionId()).isEqualTo(visionId);
    assertThat(saved.getTitle()).isEqualTo("新目標名");
    assertThat(saved.getDescription()).isEqualTo("新目標説明");
    assertThat(saved.getStartDate()).isEqualTo(START_DATE);
    assertThat(saved.getEndDate()).isEqualTo(END_DATE);
    assertThat(saved.getStatus()).isEqualTo(ProductGoalStatus.IN_PROGRESS);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("Product Goalを更新したとき、ProductGoalUpdatedイベントが発行される")
  void shouldPublishProductGoalUpdatedEvent() {
    stubFound(ProductGoalStatus.IN_PROGRESS);
    stubSave();

    service.execute(baseCommand().status(ProductGoalStatus.ACHIEVED).build());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            ProductGoalUpdated.class,
            event -> {
              assertThat(event.productGoalId()).isEqualTo(goalId);
              assertThat(event.productVisionId()).isEqualTo(visionId);
              assertThat(event.title()).isEqualTo("新目標名");
              assertThat(event.description()).isEqualTo("新目標説明");
              assertThat(event.startDate()).isEqualTo(START_DATE);
              assertThat(event.endDate()).isEqualTo(END_DATE);
              assertThat(event.status()).isEqualTo(ProductGoalStatus.ACHIEVED);
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @ParameterizedTest
  @EnumSource(
      value = ProductGoalStatus.class,
      names = {"IN_PROGRESS", "ACHIEVED", "CANCELLED"})
  @DisplayName("進行中のProduct Goalは、進行中・達成・見送りのいずれかの状態に更新できる")
  void shouldTransitFromInProgress(ProductGoalStatus target) {
    stubFound(ProductGoalStatus.IN_PROGRESS);
    stubSave();

    service.execute(baseCommand().status(target).build());

    ArgumentCaptor<ProductGoal> captor = ArgumentCaptor.forClass(ProductGoal.class);
    verify(productGoalRepository).save(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(target);
  }

  @Test
  @DisplayName("状態に未設定を指定したとき、IllegalArgumentExceptionとなり更新されない")
  void shouldRejectNotSetStatus() {
    stubFound(ProductGoalStatus.IN_PROGRESS);

    assertThatThrownBy(
            () -> service.execute(baseCommand().status(ProductGoalStatus.NOT_SET).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verify(productGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @ParameterizedTest
  @EnumSource(
      value = ProductGoalStatus.class,
      names = {"ACHIEVED", "CANCELLED"})
  @DisplayName("達成・見送りのProduct Goalは、状態を据え置いても更新できずIllegalStateExceptionとなる")
  void shouldRejectUpdateOfTerminalGoal(ProductGoalStatus current) {
    stubFound(current);

    assertThatThrownBy(() -> service.execute(baseCommand().status(current).build()))
        .isInstanceOf(IllegalStateException.class);
    verify(productGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("Product Goalが存在しないとき、EntityNotFoundExceptionとなる")
  void shouldThrowWhenProductGoalNotFound() {
    when(productGoalRepository.findById(goalId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(baseCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("目標名が空のとき、IllegalArgumentExceptionとなる")
  void shouldRejectEmptyTitle() {
    assertThatThrownBy(() -> service.execute(baseCommand().title("").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目標説明が空のとき、IllegalArgumentExceptionとなる")
  void shouldRejectEmptyDescription() {
    assertThatThrownBy(() -> service.execute(baseCommand().description("").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目標名が1000文字のとき、更新できる")
  void shouldAcceptTitleAtMaxLength() {
    stubFound(ProductGoalStatus.IN_PROGRESS);
    stubSave();
    String title = "あ".repeat(ProductGoal.TITLE_MAX_LENGTH);

    service.execute(baseCommand().title(title).build());

    ArgumentCaptor<ProductGoal> captor = ArgumentCaptor.forClass(ProductGoal.class);
    verify(productGoalRepository).save(captor.capture());
    assertThat(captor.getValue().getTitle()).hasSize(ProductGoal.TITLE_MAX_LENGTH);
  }

  @Test
  @DisplayName("目標名が1001文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectTitleOverMaxLength() {
    String title = "あ".repeat(ProductGoal.TITLE_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(baseCommand().title(title).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目標説明が1000文字のとき、更新できる")
  void shouldAcceptDescriptionAtMaxLength() {
    stubFound(ProductGoalStatus.IN_PROGRESS);
    stubSave();
    String description = "あ".repeat(ProductGoal.DESCRIPTION_MAX_LENGTH);

    service.execute(baseCommand().description(description).build());

    ArgumentCaptor<ProductGoal> captor = ArgumentCaptor.forClass(ProductGoal.class);
    verify(productGoalRepository).save(captor.capture());
    assertThat(captor.getValue().getDescription()).hasSize(ProductGoal.DESCRIPTION_MAX_LENGTH);
  }

  @Test
  @DisplayName("目標説明が1001文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectDescriptionOverMaxLength() {
    String description = "あ".repeat(ProductGoal.DESCRIPTION_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(baseCommand().description(description).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("開始日が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingStartDate() {
    assertThatThrownBy(() -> service.execute(baseCommand().startDate(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("終了日が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingEndDate() {
    assertThatThrownBy(() -> service.execute(baseCommand().endDate(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("状態が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingStatus() {
    assertThatThrownBy(() -> service.execute(baseCommand().status(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("終了日が開始日より前のとき、IllegalArgumentExceptionとなる")
  void shouldRejectEndDateBeforeStartDate() {
    assertThatThrownBy(
            () -> service.execute(baseCommand().endDate(START_DATE.minusDays(1)).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("開始日と終了日が同日のとき、更新できる")
  void shouldAcceptSameStartAndEndDate() {
    stubFound(ProductGoalStatus.IN_PROGRESS);
    stubSave();

    service.execute(baseCommand().endDate(START_DATE).build());

    ArgumentCaptor<ProductGoal> captor = ArgumentCaptor.forClass(ProductGoal.class);
    verify(productGoalRepository).save(captor.capture());
    assertThat(captor.getValue().getEndDate()).isEqualTo(START_DATE);
  }
}
