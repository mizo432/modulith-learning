import React, {useState} from 'react';
import {Box, Button, Typography} from '@mui/material';
import backlogItemService, {BacklogItem} from '../../services/backlogItemService';

interface RefinementSectionProps {
  backlogItemId: string;
  refinedAt?: string | null;
  actorEmployeeId: string | null;
  canEdit: boolean;
  onCompleted: (item: BacklogItem) => void;
  onSuccess: (message: string) => void;
  onError: (message: string) => void;
}

/** ISO日時文字列を表示用（YYYY-MM-DD HH:mm）に整形します。 */
const formatDateTime = (value: string) => value.replace('T', ' ').slice(0, 16);

/**
 * リファインメントセクション（UC-BL-018）。
 * リファインメントの完了状態（完了日時）を表示し、チームメンバーは完了を記録できる。
 * 説明・分割・受入条件・依存関係の確認と修正は詳細画面の各セクションで行い、
 * ここではその完了を記録する。
 */
const RefinementSection: React.FC<RefinementSectionProps> = ({
  backlogItemId,
  refinedAt,
  actorEmployeeId,
  canEdit,
  onCompleted,
  onSuccess,
  onError,
}) => {
  const [completing, setCompleting] = useState(false);

  const handleComplete = async () => {
    if (!actorEmployeeId) return;
    setCompleting(true);
    try {
      const updated = await backlogItemService.completeRefinement(backlogItemId, actorEmployeeId);
      onCompleted(updated);
      onSuccess('リファインメントを完了しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'リファインメントの完了に失敗しました。');
    } finally {
      setCompleting(false);
    }
  };

  return (
    <Box sx={{mt: 3, pt: 2, borderTop: '1px solid #e0e0e0'}}>
      <Typography variant="subtitle1" gutterBottom>
        リファインメント
      </Typography>
      {refinedAt ? (
        <Typography variant="body2">リファインメント完了日時: {formatDateTime(refinedAt)}</Typography>
      ) : (
        <Typography variant="body2" color="text.secondary">
          リファインメントは未実施です。
        </Typography>
      )}
      {canEdit && (
        <Box sx={{mt: 2}}>
          <Button variant="contained" onClick={handleComplete} disabled={completing}>
            リファインメントを完了する
          </Button>
        </Box>
      )}
    </Box>
  );
};

export default RefinementSection;
