package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.normalizeOptionalText;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoQuestionnaireCreated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** Kano質問票作成コマンドサービス（UC-DIS-022）。 */
@Service
@Transactional
public class CreateKanoQuestionnaireCommandService {

  private final KanoEvaluationRepository kanoEvaluationRepository;
  private final RequestRepository requestRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public CreateKanoQuestionnaireCommandService(
      KanoEvaluationRepository kanoEvaluationRepository,
      RequestRepository requestRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.kanoEvaluationRepository = kanoEvaluationRepository;
    this.requestRepository = requestRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull CreateKanoQuestionnaireCommand command) {
    if (command.getRequestId() == null) {
      throw new IllegalArgumentException("KanoEvaluation requestId must not be null");
    }
    // 質問は UC-DIS-022 の制約 1 で必須。最大長は項目辞書 2.8 で TEXT（上限なし）
    String functionalQuestion =
        checkRequiredQuestion(command.getFunctionalQuestion(), "KanoEvaluation functionalQuestion");
    String nonFunctionalQuestion =
        checkRequiredQuestion(
            command.getNonFunctionalQuestion(), "KanoEvaluation nonFunctionalQuestion");
    String questionId =
        normalizeOptionalText(
            command.getQuestionId(),
            KanoEvaluation.QUESTION_ID_MAX_LENGTH,
            "KanoEvaluation questionId");
    // Kano評価は要望に属する（物理データモデル kano_evaluation.request_id NOT NULL）
    if (!requestRepository.existsById(command.getRequestId())) {
      throw new EntityNotFoundException("Request not found: " + command.getRequestId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    // 回答数・分類は Kano評価（UC-DIS-023）で設定するため、作成時は未設定（項目辞書 2.8 に初期値なし）
    KanoEvaluation kanoEvaluation =
        KanoEvaluation.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .requestId(command.getRequestId())
            .questionId(questionId)
            .functionalQuestion(functionalQuestion)
            .nonFunctionalQuestion(nonFunctionalQuestion)
            .createdAt(now)
            .updatedAt(now)
            .build();

    KanoEvaluation saved = kanoEvaluationRepository.save(kanoEvaluation);
    eventPublisher.publishEvent(
        new KanoQuestionnaireCreated(
            saved.getId(),
            saved.getRequestId(),
            saved.getQuestionId(),
            saved.getFunctionalQuestion(),
            saved.getNonFunctionalQuestion(),
            now));
    return saved.getId();
  }

  private static String checkRequiredQuestion(@Nullable String value, String fieldName) {
    String normalized = blankToNull(value);
    if (normalized == null) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
    return normalized;
  }
}
