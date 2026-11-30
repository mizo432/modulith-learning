import React, {useCallback, useEffect, useState} from 'react';
import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import feedbackService, {
  Feedback,
  FeedbackStatus,
} from '../../services/feedbackService';
import registeredIssueService, {
  RegisteredIssue,
} from '../../services/registeredIssueService';

const STATUS_LABELS: Record<FeedbackStatus, string> = {
  NEW: '新規',
  CLASSIFIED: '分類済み',
  HANDLED: '対応済み',
};

interface FeedbackSectionProps {
  scrumTeamId: string;
  currentEmployeeId: string | null;
}

/**
 * フィードバックセクション（UC-BL-004 登録）。
 * Product Backlog 画面（SCR-010）にフィードバックの一覧と登録ダイアログを表示する。
 */
const FeedbackSection: React.FC<FeedbackSectionProps> = ({
  scrumTeamId,
  currentEmployeeId,
}) => {
  const [feedbacks, setFeedbacks] = useState<Feedback[]>([]);
  const [issues, setIssues] = useState<RegisteredIssue[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [formContent, setFormContent] = useState('');
  const [formRating, setFormRating] = useState('');
  const [formProblemId, setFormProblemId] = useState('');

  const loadFeedbacks = useCallback(async () => {
    if (!scrumTeamId) return;
    try {
      const data = await feedbackService.getFeedbacks(scrumTeamId);
      setFeedbacks(Array.isArray(data) ? data : []);
    } catch {
      setError('フィードバックの取得に失敗しました');
    }
  }, [scrumTeamId]);

  const loadIssues = useCallback(async () => {
    if (!scrumTeamId) return;
    try {
      const data = await registeredIssueService.getRegisteredIssues(scrumTeamId);
      setIssues(Array.isArray(data) ? data : []);
    } catch {
      // 関連課題の候補が取得できない場合もフィードバックの表示は継続する
      setIssues([]);
    }
  }, [scrumTeamId]);

  useEffect(() => {
    loadFeedbacks();
    loadIssues();
  }, [loadFeedbacks, loadIssues]);

  const problemTitle = (problemId?: string | null) => {
    if (!problemId) return '';
    const issue = issues.find((i) => i.id === problemId);
    return issue ? issue.title : problemId;
  };

  const handleCreate = async () => {
    if (!currentEmployeeId) return;
    try {
      await feedbackService.createFeedback({
        scrumTeamId,
        content: formContent,
        rating: formRating === '' ? undefined : Number(formRating),
        problemId: formProblemId || undefined,
        actorEmployeeId: currentEmployeeId,
      });
      setFormOpen(false);
      setFormContent('');
      setFormRating('');
      setFormProblemId('');
      setSuccessMessage('フィードバックを登録しました');
      await loadFeedbacks();
    } catch {
      setError('フィードバックの登録に失敗しました');
    }
  };

  return (
    <Box sx={{mt: 4}}>
      <Box
        sx={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          mb: 2,
        }}
      >
        <Typography variant="h6">フィードバック</Typography>
        <Button variant="contained" onClick={() => setFormOpen(true)}>
          フィードバックを登録
        </Button>
      </Box>

      {error && (
        <Alert severity="error" sx={{mb: 2}} onClose={() => setError(null)}>
          {error}
        </Alert>
      )}
      {successMessage && (
        <Alert
          severity="success"
          sx={{mb: 2}}
          onClose={() => setSuccessMessage(null)}
        >
          {successMessage}
        </Alert>
      )}

      <TableContainer component={Paper}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>内容</TableCell>
              <TableCell>評価</TableCell>
              <TableCell>状態</TableCell>
              <TableCell>関連課題</TableCell>
              <TableCell>提出者</TableCell>
              <TableCell>登録日時</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {feedbacks.map((feedback) => (
              <TableRow key={feedback.id}>
                <TableCell>{feedback.content}</TableCell>
                <TableCell>{feedback.rating ?? ''}</TableCell>
                <TableCell>{STATUS_LABELS[feedback.status]}</TableCell>
                <TableCell>{problemTitle(feedback.problemId)}</TableCell>
                <TableCell>{feedback.submitterEmployeeId}</TableCell>
                <TableCell>{feedback.createdAt}</TableCell>
              </TableRow>
            ))}
            {feedbacks.length === 0 && (
              <TableRow>
                <TableCell colSpan={6}>フィードバックはありません</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <Dialog open={formOpen} onClose={() => setFormOpen(false)} fullWidth>
        <DialogTitle>フィードバックを登録</DialogTitle>
        <DialogContent>
          <TextField
            label="内容"
            value={formContent}
            onChange={(e) => setFormContent(e.target.value)}
            fullWidth
            required
            multiline
            rows={3}
            inputProps={{maxLength: 2000}}
            sx={{mt: 1, mb: 2}}
          />
          <TextField
            label="評価"
            value={formRating}
            onChange={(e) => setFormRating(e.target.value)}
            fullWidth
            type="number"
            sx={{mb: 2}}
          />
          <TextField
            label="関連課題"
            value={formProblemId}
            onChange={(e) => setFormProblemId(e.target.value)}
            fullWidth
            select
          >
            <MenuItem value="">関連付けない</MenuItem>
            {issues.map((issue) => (
              <MenuItem key={issue.id} value={issue.id}>
                {issue.title}
              </MenuItem>
            ))}
          </TextField>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setFormOpen(false)}>キャンセル</Button>
          <Button
            variant="contained"
            onClick={handleCreate}
            disabled={!formContent.trim()}
          >
            保存
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default FeedbackSection;
