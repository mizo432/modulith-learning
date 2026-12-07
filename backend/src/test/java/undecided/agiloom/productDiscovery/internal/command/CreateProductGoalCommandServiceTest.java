package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalCreated;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("CreateProductGoalCommandServiceのテスト")
class CreateProductGoalCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 7, 18, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);
  private static final LocalDate START_DATE = LocalDate.of(2027, 1, 1);
  private static final LocalDate END_DATE = LocalDate.of(2027, 3, 31);

  @Mock private ProductGoalRepository productGoalRepository;
  @Mock private ProductVisionRepository productVisionRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateProductGoalCommandService service;
  private SnowflakeId goalId;
  private SnowflakeId visionId;

  @BeforeEach
  void setUp() {
    goalId = SnowflakeId.of(901L);
    visionId = SnowflakeId.of(900L);
    service =
        new CreateProductGoalCommandService(
            productGoalRepository,
            productVisionRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private CreateProductGoalCommand.CreateProductGoalCommandBuilder baseCommand() {
    return CreateProductGoalCommand.builder()
        .productVisionId(visionId)
        .title("要求と実装のトレースを一元化する")
        .description("要求から実装までの対応関係を画面で追えるようにする")
        .startDate(START_DATE)
        .endDate(END_DATE);
  }

  private void stubSave() {
    when(productVisionRepository.existsById(visionId)).thenReturn(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(goalId);
    when(productGoalRepository.save(any(ProductGoal.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("Product Goalを作成したとき、全項目が保存され状態が進行中となりIDが返る")
  void shouldSaveProductGoalWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(baseCommand().build());

    assertThat(result).isEqualTo(goalId);
    ArgumentCaptor<ProductGoal> captor = ArgumentCaptor.forClass(ProductGoal.class);
    verify(productGoalRepository).save(captor.capture());
    ProductGoal saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(goalId);
    assertThat(saved.getProductVisionId()).isEqualTo(visionId);
    assertThat(saved.getTitle()).isEqualTo("要求と実装のトレースを一元化する");
    assertThat(saved.getDescription()).isEqualTo("要求から実装までの対応関係を画面で追えるようにする");
    assertThat(saved.getStartDate()).isEqualTo(START_DATE);
    assertThat(saved.getEndDate()).isEqualTo(END_DATE);
    assertThat(saved.getStatus()).isEqualTo(ProductGoalStatus.IN_PROGRESS);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("Product Goalを作成したとき、ProductGoalCreatedイベントが発行される")
  void shouldPublishProductGoalCreatedEvent() {
    stubSave();

    service.execute(baseCommand().build());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            ProductGoalCreated.class,
            event -> {
              assertThat(event.productGoalId()).isEqualTo(goalId);
              assertThat(event.productVisionId()).isEqualTo(visionId);
              assertThat(event.title()).isEqualTo("要求と実装のトレースを一元化する");
              assertThat(event.description()).isEqualTo("要求から実装までの対応関係を画面で追えるようにする");
              assertThat(event.startDate()).isEqualTo(START_DATE);
              assertThat(event.endDate()).isEqualTo(END_DATE);
              assertThat(event.status()).isEqualTo(ProductGoalStatus.IN_PROGRESS);
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("開始日と終了日が同日のとき、作成できる")
  void shouldAllowSameStartAndEndDate() {
    stubSave();

    SnowflakeId result = service.execute(baseCommand().endDate(START_DATE).build());

    assertThat(result).isEqualTo(goalId);
  }

  @Test
  @DisplayName("目標名と目標説明がちょうど1000文字のとき、作成できる")
  void shouldAllowMaxLength() {
    stubSave();

    SnowflakeId result =
        service.execute(
            baseCommand()
                .title("あ".repeat(ProductGoal.TITLE_MAX_LENGTH))
                .description("い".repeat(ProductGoal.DESCRIPTION_MAX_LENGTH))
                .build());

    assertThat(result).isEqualTo(goalId);
    assertThat(ProductGoal.TITLE_MAX_LENGTH).isEqualTo(1000);
    assertThat(ProductGoal.DESCRIPTION_MAX_LENGTH).isEqualTo(1000);
  }

  @Test
  @DisplayName("目標名が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleIsEmpty() {
    assertThatThrownBy(() -> service.execute(baseCommand().title("").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目標説明が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenDescriptionIsEmpty() {
    assertThatThrownBy(() -> service.execute(baseCommand().description("").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目標名が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleTooLong() {
    assertThatThrownBy(() -> service.execute(baseCommand().title("あ".repeat(1001)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("目標説明が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenDescriptionTooLong() {
    assertThatThrownBy(
            () -> service.execute(baseCommand().description("あ".repeat(1001)).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("開始日が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenStartDateIsNull() {
    assertThatThrownBy(() -> service.execute(baseCommand().startDate(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("終了日が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenEndDateIsNull() {
    assertThatThrownBy(() -> service.execute(baseCommand().endDate(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("終了日が開始日より前のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenEndDateIsBeforeStartDate() {
    assertThatThrownBy(
            () -> service.execute(baseCommand().endDate(START_DATE.minusDays(1)).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("Product Visionが未指定のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenProductVisionIdIsNull() {
    assertThatThrownBy(() -> service.execute(baseCommand().productVisionId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("Product Visionが存在しないとき、EntityNotFoundExceptionとなる")
  void shouldThrowWhenProductVisionNotFound() {
    when(productVisionRepository.existsById(visionId)).thenReturn(false);

    assertThatThrownBy(() -> service.execute(baseCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(productGoalRepository, eventPublisher);
  }
}
