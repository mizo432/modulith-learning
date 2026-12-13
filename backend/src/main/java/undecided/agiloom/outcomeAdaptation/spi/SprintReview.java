package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review エンティティ（INF-SR-01）。
 *
 * <p>1 つの Sprint に対して 1 つだけ作成する（INF-SR-01 の単一性、UC-SR-001 制約2）。
 * 対象 Sprint は他モジュール（sprintExecution）の管理対象のため、ID で参照する。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "sprint_reviews",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_sprint_reviews_sprint", columnNames = {"sprint_id"})
    })
@Getter
public class SprintReview {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintReview() {}

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** Sprint Review の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 対象 Sprint の ID。一意制約により Sprint ごとに 1 つだけ作成できる。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** 開催日。 */
  @Column(name = "review_date", nullable = false)
  protected LocalDate reviewDate;

  /** 状態（INF-SR-11）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected SprintReviewStatus status;

  /** 成果（任意、UC-SR-002）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String summary;

  /** デモ対象インクリメント（INF-SR-04、UC-SR-002）。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "sprint_review_id", nullable = false, updatable = false)
  protected List<SprintReviewDemoTarget> demoTargets = new ArrayList<>();

  /** 未完了の Sprint Backlog 項目とその理由（UC-SR-002 代替フロー4a・制約2）。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "sprint_review_id", nullable = false, updatable = false)
  protected List<SprintReviewIncompleteItem> incompleteItems = new ArrayList<>();

  /** Review議題（INF-SR-03、UC-SR-004）。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "sprint_review_id", nullable = false, updatable = false)
  protected List<ReviewAgenda> agendaItems = new ArrayList<>();

  /**
   * Review 参加者（INF-SR-02、UC-SR-003）。物理データモデルの {@code attendees} 列に JSON で保存する。
   *
   * <p>登録のたびに新しい変更不可のリストを代入し、変更として検出させて version を進める。
   */
  @Convert(converter = ReviewParticipant.ReviewParticipantListConverter.class)
  @Column(name = "attendees", columnDefinition = "TEXT")
  protected List<ReviewParticipant> participants = List.of();

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 論理削除日時。null の場合は未削除。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

  private SprintReview(
      SnowflakeId id,
      SnowflakeId sprintId,
      LocalDate reviewDate,
      SprintReviewStatus status,
      LocalDateTime now) {
    this.id = id;
    this.sprintId = sprintId;
    this.reviewDate = reviewDate;
    this.status = status;
    this.createdAt = now;
    this.updatedAt = now;
  }

  /**
   * Sprint Review を開始する（UC-SR-001）。状態は準備中（PREPARING）になる。
   *
   * @param id Sprint Review の ID
   * @param sprintId 対象 Sprint の ID
   * @param reviewDate 開催日
   * @param now 作成日時
   * @return 準備中の Sprint Review
   */
  public static SprintReview start(
      SnowflakeId id, SnowflakeId sprintId, LocalDate reviewDate, LocalDateTime now) {
    return new SprintReview(id, sprintId, reviewDate, SprintReviewStatus.PREPARING, now);
  }

  /**
   * Sprint Review を準備する（UC-SR-002）。準備中（PREPARING）のときだけ準備でき、状態は準備完了（PREPARED）になる。
   *
   * <p>準備内容と Sprint Backlog との照合は呼び出し側で行う。
   *
   * @param summary 成果（任意）
   * @param demoTargets デモ対象インクリメント
   * @param incompleteItems 未完了の Sprint Backlog 項目とその理由
   * @param now 準備日時
   * @throws IllegalStateException 準備中でない場合（何も変更しない、TR-SR-02）
   */
  public void prepare(
      @Nullable String summary,
      List<SprintReviewDemoTarget> demoTargets,
      List<SprintReviewIncompleteItem> incompleteItems,
      LocalDateTime now) {
    requirePreparable();
    this.summary = summary;
    this.demoTargets.addAll(demoTargets);
    this.incompleteItems.addAll(incompleteItems);
    this.status = SprintReviewStatus.PREPARED;
    this.updatedAt = now;
  }

  /**
   * 準備できる状態か（準備中 PREPARING か）を検証する（UC-SR-002、TR-SR-02）。
   *
   * <p>準備内容の照合より前に状態の不整合を返すため、呼び出し側が {@link #prepare} の前にも使う。
   *
   * @throws IllegalStateException 準備中でない場合
   */
  public void requirePreparable() {
    if (status != SprintReviewStatus.PREPARING) {
      throw new IllegalStateException(
          "Sprint Review can only be prepared while preparing: sprint "
              + sprintId.value()
              + " is "
              + status);
    }
  }

  /**
   * Review議題を設定する（UC-SR-004）。渡した一覧でこの Sprint Review の議題全体を設定し直す。
   *
   * <p>議題名が同じ議題は既存の議題として扱い（INF-SR-03 の同一性）、ID と作成日時を保ったまま区分・順序・説明を更新する
   * （代替フロー3a）。一覧にない議題は削除し、新しい議題名の議題は追加する。
   *
   * @param newAgendaItems 設定する議題の一覧
   * @param now 設定日時
   * @throws IllegalStateException 準備中・準備完了でない場合（何も変更しない）
   * @throws IllegalArgumentException 議題名が重複する、または必須議題（Sprint Goalの確認・成果デモ）がない場合（何も変更しない、制約1）
   */
  public void setAgenda(List<ReviewAgenda> newAgendaItems, LocalDateTime now) {
    requireAgendaSettable();
    requireValidAgenda(newAgendaItems);

    Map<String, ReviewAgenda> currentByTitle = new HashMap<>();
    for (ReviewAgenda agenda : agendaItems) {
      currentByTitle.put(agenda.getTitle(), agenda);
    }
    Set<String> newTitles = new HashSet<>();
    for (ReviewAgenda agenda : newAgendaItems) {
      newTitles.add(agenda.getTitle());
    }
    agendaItems.removeIf(agenda -> !newTitles.contains(agenda.getTitle()));
    for (ReviewAgenda agenda : newAgendaItems) {
      ReviewAgenda current = currentByTitle.get(agenda.getTitle());
      if (current == null) {
        agendaItems.add(agenda);
      } else {
        current.resetBy(agenda);
      }
    }
    this.updatedAt = now;
  }

  /** 議題名の重複と必須議題を照合する（INF-SR-03 の同一性、UC-SR-004 制約1）。必須議題は区分で判定する（ADR-003）。 */
  private static void requireValidAgenda(List<ReviewAgenda> newAgendaItems) {
    Set<String> titles = new HashSet<>();
    Set<ReviewAgendaType> types = new HashSet<>();
    for (ReviewAgenda agenda : newAgendaItems) {
      if (!titles.add(agenda.getTitle())) {
        throw new IllegalArgumentException("Duplicate agenda title: " + agenda.getTitle());
      }
      types.add(agenda.getAgendaType());
    }
    for (ReviewAgendaType required :
        List.of(ReviewAgendaType.SPRINT_GOAL_CHECK, ReviewAgendaType.INCREMENT_DEMO)) {
      if (!types.contains(required)) {
        throw new IllegalArgumentException("Required agenda is missing: " + required);
      }
    }
  }

  /**
   * 議題を設定できる状態か（準備中 PREPARING または準備完了 PREPARED か）を検証する（UC-SR-004）。
   *
   * <p>議題の照合より前に状態の不整合を返すため、呼び出し側が {@link #setAgenda} の前にも使う。
   *
   * @throws IllegalStateException 準備中・準備完了でない場合
   */
  public void requireAgendaSettable() {
    if (!isPreparingOrPrepared()) {
      throw new IllegalStateException(
          "Agenda can only be set while the Sprint Review is preparing or prepared: sprint "
              + sprintId.value()
              + " is "
              + status);
    }
  }

  /**
   * Review 参加者を登録する（UC-SR-003）。登録済みの参加者は残し、新しい参加者を加える。
   *
   * <p>チーム構成との照合（制約1・2）は呼び出し側で行う。
   *
   * @param newParticipants 新しく登録する参加者
   * @param now 登録日時
   * @throws IllegalStateException 準備中・準備完了でない場合（何も変更しない）
   * @throws IllegalArgumentException 参加者名が、今回の参加者の中または登録済みの参加者と重複する場合（何も変更しない、INF-SR-02 の同一性）
   */
  public void registerParticipants(List<ReviewParticipant> newParticipants, LocalDateTime now) {
    requireParticipantsRegistrable();
    Set<String> names = new HashSet<>();
    for (ReviewParticipant participant : participants) {
      names.add(participant.name());
    }
    for (ReviewParticipant participant : newParticipants) {
      if (!names.add(participant.name())) {
        throw new IllegalArgumentException(
            "Duplicate participant name in Sprint Review: " + participant.name());
      }
    }
    this.participants = Stream.concat(participants.stream(), newParticipants.stream()).toList();
    this.updatedAt = now;
  }

  /**
   * 参加者を登録できる状態か（準備中 PREPARING または準備完了 PREPARED か）を検証する（UC-SR-003）。
   *
   * <p>参加者の照合より前に状態の不整合を返すため、呼び出し側が {@link #registerParticipants} の前にも使う。
   *
   * @throws IllegalStateException 準備中・準備完了でない場合
   */
  public void requireParticipantsRegistrable() {
    if (!isPreparingOrPrepared()) {
      throw new IllegalStateException(
          "Participants can only be registered while the Sprint Review is preparing or prepared:"
              + " sprint "
              + sprintId.value()
              + " is "
              + status);
    }
  }

  /**
   * インクリメントのデモを記録する（UC-SR-006 基本フロー2〜6、代替フロー4a）。選んだデモ対象に説明・成否・実施結果・失敗の理由・
   * 実施日時を記録し、更新日時を実施日時にする。記録済みのデモ対象は上書きする（INF-SR-04 の操作は更新、代替フロー2a）。
   *
   * <p>DoD の照合（制約1）は呼び出し側で行う。
   *
   * @param demoTargetId デモ対象の ID
   * @param description 説明。null の場合は準備時の説明を残す
   * @param outcome デモの成否
   * @param result 実施結果（任意）
   * @param failureReason 失敗の理由。成否が失敗のときは必須、成功のときは指定できない
   * @param now 実施日時
   * @throws IllegalStateException 開催中でない場合（何も変更しない、前置条件）
   * @throws EntityNotFoundException この Sprint Review に準備したデモ対象でない場合（何も変更しない、前置条件）
   * @throws IllegalArgumentException 失敗で失敗の理由が空、または成功で失敗の理由を指定した場合（何も変更しない）
   */
  public void demonstrate(
      SnowflakeId demoTargetId,
      @Nullable String description,
      DemoOutcome outcome,
      @Nullable String result,
      @Nullable String failureReason,
      LocalDateTime now) {
    requireDemonstrable();
    SprintReviewDemoTarget target =
        findDemoTarget(demoTargetId)
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Demo target not found in Sprint Review: " + demoTargetId.value()));
    requireConsistentFailureReason(outcome, failureReason);
    target.recordDemo(description, outcome, result, failureReason, now);
    this.updatedAt = now;
  }

  /** 失敗のときだけ失敗の理由を記録できることを照合する（UC-SR-006 代替フロー4a）。成否は区分で判定する（ADR-003）。 */
  private static void requireConsistentFailureReason(
      DemoOutcome outcome, @Nullable String failureReason) {
    if (outcome == DemoOutcome.FAILED) {
      if (failureReason == null || failureReason.isBlank()) {
        throw new IllegalArgumentException("Failure reason is required for a failed demo");
      }
    } else if (failureReason != null) {
      throw new IllegalArgumentException("Failure reason can only be recorded for a failed demo");
    }
  }

  /**
   * デモを記録できる状態か（開催中 IN_PROGRESS か）を検証する（UC-SR-006 前置条件「Sprint Reviewが実施中であること」）。
   *
   * <p>デモ対象と DoD の照合より前に状態の不整合を返すため、呼び出し側が {@link #demonstrate} の前にも使う。
   *
   * @throws IllegalStateException 開催中でない場合
   */
  public void requireDemonstrable() {
    requireInProgress("Increments can only be demonstrated");
  }

  /**
   * Sprint の成果を確認できる状態か（準備完了 PREPARED・開催中 IN_PROGRESS・完了 COMPLETED か）を検証する
   * （UC-SR-005 前置条件「Sprint Review が準備されていること（UC-SR-002 完了）」）。
   *
   * @throws IllegalStateException 未準備・準備中の場合
   */
  public void requireOutcomeConfirmable() {
    if (status != SprintReviewStatus.PREPARED
        && status != SprintReviewStatus.IN_PROGRESS
        && status != SprintReviewStatus.COMPLETED) {
      throw new IllegalStateException(
          "Sprint outcome can only be confirmed after the Sprint Review is prepared: sprint "
              + sprintId.value()
              + " is "
              + status);
    }
  }

  /**
   * Sprint Review の結果を確認できる状態か（完了 COMPLETED か）を検証する（UC-SR-014 前置条件「Sprint Reviewが完了していること」）。
   * 状態は enum 定数で判定する（ADR-003）。
   *
   * @throws IllegalStateException 完了していない場合
   */
  public void requireResultConfirmable() {
    if (status != SprintReviewStatus.COMPLETED) {
      throw new IllegalStateException(
          "Sprint Review result can only be confirmed after the Sprint Review is completed: sprint "
              + sprintId.value()
              + " is "
              + status);
    }
  }

  /**
   * フィードバックを記録できる状態か（開催中 IN_PROGRESS か）を検証する（UC-SR-007 前置条件「Sprint Reviewが実施中であること」）。
   *
   * @throws IllegalStateException 開催中でない場合
   */
  public void requireFeedbackRecordable() {
    requireInProgress("Feedback can only be recorded");
  }

  /**
   * Sprint Review を終了する（UC-SR-013 基本フロー6・7）。開催中（IN_PROGRESS）のときだけ終了でき、状態は完了（COMPLETED）になる
   * （TR-SR-04）。
   *
   * <p>終了できるかどうかは状態遷移の妥当性だけで決め、フィードバックの記録状況や決定事項の有無では拒否しない（代替フロー2a）。
   *
   * @param now 終了日時
   * @throws IllegalStateException 開催中でない場合（何も変更しない、前置条件「Sprint Reviewが実施中であること」）
   */
  public void end(LocalDateTime now) {
    requireInProgress("Sprint Review can only be ended");
    this.status = SprintReviewStatus.COMPLETED;
    this.updatedAt = now;
  }

  /**
   * 決定事項を記録できる状態か（開催中 IN_PROGRESS か）を検証する（UC-SR-012 前置条件「Sprint Reviewが実施中であること」）。
   *
   * @throws IllegalStateException 開催中でない場合
   */
  public void requireDecisionRecordable() {
    requireInProgress("Review decisions can only be recorded");
  }

  /**
   * 開催中（IN_PROGRESS）であることを検証する。状態は enum 定数で判定する（ADR-003）。
   *
   * @param what メッセージの先頭に置く、開催中にしかできない操作（例: {@code "Feedback can only be recorded"}）
   * @throws IllegalStateException 開催中でない場合
   */
  private void requireInProgress(String what) {
    if (status != SprintReviewStatus.IN_PROGRESS) {
      throw new IllegalStateException(
          what
              + " while the Sprint Review is in progress: sprint "
              + sprintId.value()
              + " is "
              + status);
    }
  }

  /**
   * この Sprint Review に準備したデモ対象を ID で探す（UC-SR-006 前置条件「デモ対象のインクリメントが準備されていること」）。
   *
   * @param demoTargetId デモ対象の ID
   * @return 準備したデモ対象。なければ空
   */
  public Optional<SprintReviewDemoTarget> findDemoTarget(SnowflakeId demoTargetId) {
    return demoTargets.stream().filter(target -> target.getId().equals(demoTargetId)).findFirst();
  }

  /** 準備中（PREPARING）または準備完了（PREPARED）か。議題の設定と参加者の登録ができる状態。 */
  private boolean isPreparingOrPrepared() {
    return status == SprintReviewStatus.PREPARING || status == SprintReviewStatus.PREPARED;
  }

  /** Review議題を順序（displayOrder）の昇順で返す（変更不可）。 */
  public List<ReviewAgenda> getAgendaItems() {
    return agendaItems.stream()
        .sorted(Comparator.comparingInt(ReviewAgenda::getDisplayOrder))
        .toList();
  }

  /** Review 参加者を返す（変更不可）。 */
  public List<ReviewParticipant> getParticipants() {
    return participants;
  }

  /** デモ対象インクリメントを返す（変更不可）。 */
  public List<SprintReviewDemoTarget> getDemoTargets() {
    return Collections.unmodifiableList(demoTargets);
  }

  /** 未完了の Sprint Backlog 項目とその理由を返す（変更不可）。 */
  public List<SprintReviewIncompleteItem> getIncompleteItems() {
    return Collections.unmodifiableList(incompleteItems);
  }
}
