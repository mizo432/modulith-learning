import React, {useState} from 'react';
import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  TextField,
  Typography,
} from '@mui/material';
import backlogItemService, {BacklogItem} from '../../services/backlogItemService';

interface BusinessRuleSectionProps {
  backlogItemId: string;
  businessRuleContent?: string | null;
  businessRuleException?: string | null;
  businessRuleAcceptanceCriteria?: string | null;
  actorEmployeeId: string | null;
  canEdit: boolean;
  onRegistered: (item: BacklogItem) => void;
  onSuccess: (message: string) => void;
  onError: (message: string) => void;
}

/**
 * 業務ルールセクション（UC-BL-014）。
 * 登録済みの業務ルール（内容・例外・受入条件）を表示し、チームメンバーは登録（上書き）できる。
 * 内容は必須で2000文字以内。
 */
const BusinessRuleSection: React.FC<BusinessRuleSectionProps> = ({
  backlogItemId,
  businessRuleContent,
  businessRuleException,
  businessRuleAcceptanceCriteria,
  actorEmployeeId,
  canEdit,
  onRegistered,
  onSuccess,
  onError,
}) => {
  const [dialogOpen, setDialogOpen] = useState(false);
  const [content, setContent] = useState('');
  const [exception, setException] = useState('');
  const [acceptanceCriteria, setAcceptanceCriteria] = useState('');

  const openDialog = () => {
    setContent(businessRuleContent ?? '');
    setException(businessRuleException ?? '');
    setAcceptanceCriteria(businessRuleAcceptanceCriteria ?? '');
    setDialogOpen(true);
  };

  const handleRegister = async () => {
    if (!actorEmployeeId) return;
    try {
      const updated = await backlogItemService.registerBusinessRule(backlogItemId, {
        content,
        exception: exception || undefined,
        acceptanceCriteria: acceptanceCriteria || undefined,
        actorEmployeeId,
      });
      setDialogOpen(false);
      onRegistered(updated);
      onSuccess('業務ルールを登録しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? '業務ルールの登録に失敗しました。');
    }
  };

  return (
    <Box sx={{mt: 3, pt: 2, borderTop: '1px solid #e0e0e0'}}>
      <Typography variant="subtitle1" gutterBottom>
        業務ルール
      </Typography>
      {businessRuleContent ? (
        <>
          <Typography variant="body2" sx={{mt: 1}}>
            内容
          </Typography>
          <Typography variant="body2" sx={{whiteSpace: 'pre-wrap'}}>
            {businessRuleContent}
          </Typography>
          {businessRuleException && (
            <>
              <Typography variant="body2" sx={{mt: 2}}>
                例外
              </Typography>
              <Typography variant="body2" sx={{whiteSpace: 'pre-wrap'}}>
                {businessRuleException}
              </Typography>
            </>
          )}
          {businessRuleAcceptanceCriteria && (
            <>
              <Typography variant="body2" sx={{mt: 2}}>
                受入条件
              </Typography>
              <Typography variant="body2" sx={{whiteSpace: 'pre-wrap'}}>
                {businessRuleAcceptanceCriteria}
              </Typography>
            </>
          )}
        </>
      ) : (
        <Typography variant="body2" color="text.secondary">
          業務ルールは登録されていません。
        </Typography>
      )}
      {canEdit && (
        <Box sx={{mt: 2}}>
          <Button variant="contained" onClick={openDialog}>
            業務ルールを登録
          </Button>
        </Box>
      )}
      <Dialog open={dialogOpen} onClose={() => setDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>業務ルールを登録</DialogTitle>
        <DialogContent>
          <TextField
            label="内容"
            value={content}
            onChange={(e) => setContent(e.target.value)}
            required
            multiline
            rows={4}
            fullWidth
            margin="normal"
            inputProps={{maxLength: 2000}}
            helperText={`${content.length} / 2000`}
          />
          <TextField
            label="例外"
            value={exception}
            onChange={(e) => setException(e.target.value)}
            multiline
            rows={2}
            fullWidth
            margin="normal"
          />
          <TextField
            label="受入条件"
            value={acceptanceCriteria}
            onChange={(e) => setAcceptanceCriteria(e.target.value)}
            multiline
            rows={2}
            fullWidth
            margin="normal"
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDialogOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={handleRegister} disabled={content.trim() === ''}>
            登録する
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default BusinessRuleSection;
