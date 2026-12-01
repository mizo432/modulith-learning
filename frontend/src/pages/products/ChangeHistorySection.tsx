import React, {useEffect, useState} from 'react';
import {Box, Typography} from '@mui/material';
import backlogItemService, {
  BacklogItemChangeHistory,
  BacklogItemStatus,
} from '../../services/backlogItemService';

interface ChangeHistorySectionProps {
  backlogItemId: string;
}

/** ステータスの表示ラベル（バックエンドの区分値ラベルに対応）。 */
const STATUS_LABELS: Record<BacklogItemStatus, string> = {
  SUGGESTED: '提案済み',
  ACCEPTED: '受入済み',
  FROZEN: '凍結',
  READY: '準備完了',
  ESTIMATED: '見積もり済み',
  IN_PROGRESS: '進行中',
  DONE: '完了',
};

/** ISO日時文字列を表示用（YYYY-MM-DD HH:mm）に整形します。 */
const formatDateTime = (value: string) => value.replace('T', ' ').slice(0, 16);

/** 変更内容を表示用テキストへ変換します。 */
const describeChange = (entry: BacklogItemChangeHistory): string => {
  if (entry.changeType === 'STATUS_CHANGE') {
    const from = entry.fromStatus ? STATUS_LABELS[entry.fromStatus] : '';
    const to = entry.toStatus ? STATUS_LABELS[entry.toStatus] : '';
    return `ステータス変更: ${from} → ${to}`;
  }
  const previous = entry.previousSprintId ?? '未割当';
  const current = entry.sprintId ?? '未割当';
  return `スプリント割当: ${previous} → ${current}`;
};

/**
 * 変更履歴セクション（UC-BL-020）。
 * バックログ項目のステータス変更とスプリント割当変更の履歴を新しい順に表示する。
 * ソース管理情報（コミット・ブランチ・PR）の表示は UC-BL-025 の範囲。
 */
const ChangeHistorySection: React.FC<ChangeHistorySectionProps> = ({backlogItemId}) => {
  const [histories, setHistories] = useState<BacklogItemChangeHistory[]>([]);

  useEffect(() => {
    let cancelled = false;
    // Promise.resolve() 経由で呼ぶことで、サービス側の同期例外も catch 側へ流す
    Promise.resolve()
      .then(() => backlogItemService.getChangeHistory(backlogItemId))
      .then((loaded) => {
        if (!cancelled) {
          setHistories(loaded ?? []);
        }
      })
      .catch(() => {
        // 読み込み失敗時は空の一覧として表示する（詳細画面全体は止めない）
        if (!cancelled) {
          setHistories([]);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [backlogItemId]);

  return (
    <Box sx={{mt: 3, pt: 2, borderTop: '1px solid #e0e0e0'}}>
      <Typography variant="subtitle1" gutterBottom>
        変更履歴
      </Typography>
      {histories.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          変更履歴はありません。
        </Typography>
      ) : (
        histories.map((entry) => (
          <Box key={entry.id} sx={{mt: 1}}>
            <Typography variant="body2">
              {formatDateTime(entry.occurredAt)} {describeChange(entry)}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              実施者ID: {entry.actorEmployeeId}
            </Typography>
          </Box>
        ))
      )}
    </Box>
  );
};

export default ChangeHistorySection;
