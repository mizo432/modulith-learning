package undecided.generic.documentMgmt.internal;
import java.time.Clock;

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.generic.documentMgmt.spi.Document;

/**
 * 帳票論理削除のコマンドサービス。
 *
 * <p>削除権限はアップロード者のみ。論理削除では MinIO のオブジェクトは残す。
 * 既に論理削除済みの帳票を再度削除しようとした場合はエラーとなる。
 */
@Service
@Transactional
class DeleteDocumentCommandService {

  private final DocumentRepository documentRepository;
  private final Clock clock;

  DeleteDocumentCommandService(DocumentRepository documentRepository, Clock clock) {
    this.documentRepository = documentRepository;
    this.clock = clock;
  }

  /**
   * 帳票を論理削除する。
   *
   * @param command 論理削除コマンド
   * @throws IllegalArgumentException 帳票が見つからない場合
   * @throws DocumentPermissionDeniedException アップロード者以外が削除しようとした場合
   * @throws IllegalStateException 既に論理削除済みの場合
   */
  void execute(@NonNull DeleteDocumentCommand command) {
    Document document =
        documentRepository
            .findById(command.getDocumentId())
            .orElseThrow(
                () -> new IllegalArgumentException("帳票が存在しません: " + command.getDocumentId()));

    boolean isUploader =
        command.getActorEmployeeId() != null
            && document.getUploaderEmployeeId() != null
            && document.getUploaderEmployeeId().equals(command.getActorEmployeeId());
    if (!isUploader) {
      throw new DocumentPermissionDeniedException(
          "帳票を削除する権限がありません。削除できるのはアップロードした本人のみです");
    }

    document.softDelete(LocalDateTime.now(clock));
    documentRepository.save(document);
  }
}
