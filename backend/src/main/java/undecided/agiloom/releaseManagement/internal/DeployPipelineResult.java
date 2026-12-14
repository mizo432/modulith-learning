package undecided.agiloom.releaseManagement.internal;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.DeployResultStatus;

/**
 * ES-04（CI/CD パイプライン）から取得したデプロイの結果（UC-AD-007 基本フロー5）。
 *
 * @param status デプロイ結果の状態
 * @param errorMessage エラーメッセージ（なければ null。最大文字数に切り詰め済み）
 */
record DeployPipelineResult(DeployResultStatus status, @Nullable String errorMessage) {}
