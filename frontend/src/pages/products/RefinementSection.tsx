import React from 'react';
import {Box, Typography} from '@mui/material';
import {BacklogItem} from '../../services/backlogItemService';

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
 * リファインメントの完了状態（完了日時）を表示します。
 */
const RefinementSection: React.FC<RefinementSectionProps> = ({refinedAt}) => {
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
    </Box>
  );
};

export default RefinementSection;
