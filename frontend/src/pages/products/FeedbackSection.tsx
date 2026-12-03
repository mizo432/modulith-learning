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
  FeedbackCategory,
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

const CATEGORY_LABELS: Record<FeedbackCategory, string> = {
  FEATURE_REQUEST: '機能要望',
  BUG_REPORT: '不具合報告',
  IMPROVEMENT: '改善提案',
  QUESTION: '質問',
  OTHER: 'その他',
};

const FormDialogActions: React.FC<{
  onClose: () => void;
  onSave: () => void;
  saveDisabled?: boolean;
}> = ({onClose, onSave, saveDisabled}) => (
  <DialogActions>
    <Button onClick={onClose}>キャンセル</Button>
    <Button variant="contained" onClick={onSave} disabled={saveDisabled}>
      保存
    </Button>
  </DialogActions>
);

const StatusSelectField: React.FC<{
  status: FeedbackStatus;
  onStatusChange: (value: FeedbackStatus) => void;
}> = ({status, onStatusChange}) => (
  <TextField
    label="対応状況"
    value={status}
    onChange={(e) => onStatusChange(e.target.value as FeedbackStatus)}
    fullWidth
    required
    select
    sx={{mt: 1, mb: 2}}
  >
    {(Object.keys(STATUS_LABELS) as FeedbackStatus[]).map((key) => (
      <MenuItem key={key} value={key}>
        {STATUS_LABELS[key]}
      </MenuItem>
    ))}
  </TextField>
);

const CategorySelectField: React.FC<{
  category: FeedbackCategory | '';
  onCategoryChange: (value: FeedbackCategory | '') => void;
}> = ({category, onCategoryChange}) => (
  <TextField
    label="分類"
    value={category}
    onChange={(e) =>
      onCategoryChange(e.target.value as FeedbackCategory | '')
    }
    fullWidth
    select
    sx={{mb: 2}}
  >
    <MenuItem value="">未設定</MenuItem>
    {(Object.keys(CATEGORY_LABELS) as FeedbackCategory[]).map((key) => (
      <MenuItem key={key} value={key}>
        {CATEGORY_LABELS[key]}
      </MenuItem>
    ))}
  </TextField>
);

const FeedbackSectionHeader: React.FC<{onRegister: () => void}> = ({
  onRegister,
}) => (
  <Box
    sx={{
      display: 'flex',
      justifyContent: 'space-between',
      alignItems: 'center',
      mb: 2,
    }}
  >
    <Typography variant="h6">フィードバック</Typography>
    <Button variant="contained" onClick={onRegister}>
      フィードバックを登録
    </Button>
  </Box>
);

const FeedbackAlerts: React.FC<{
  error: string | null;
  successMessage: string | null;
  onCloseError: () => void;
  onCloseSuccess: () => void;
}> = ({error, successMessage, onCloseError, onCloseSuccess}) => (
  <>
    {error && (
      <Alert severity="error" sx={{mb: 2}} onClose={onCloseError}>
        {error}
      </Alert>
    )}
    {successMessage && (
      <Alert severity="success" sx={{mb: 2}} onClose={onCloseSuccess}>
        {successMessage}
      </Alert>
    )}
  </>
);

const FeedbackTable: React.FC<{
  feedbacks: Feedback[];
  problemTitle: (problemId?: string | null) => string;
  onEdit: (feedback: Feedback) => void;
  onDetail: (feedback: Feedback) => void;
}> = ({feedbacks, problemTitle, onEdit, onDetail}) => (
  <TableContainer component={Paper}>
    <Table size="small">
      <TableHead>
        <TableRow>
          <TableCell>内容</TableCell>
          <TableCell>評価</TableCell>
          <TableCell>状態</TableCell>
          <TableCell>分類</TableCell>
          <TableCell>判断理由</TableCell>
          <TableCell>関連課題</TableCell>
          <TableCell>提出者</TableCell>
          <TableCell>登録日時</TableCell>
          <TableCell>操作</TableCell>
        </TableRow>
      </TableHead>
      <TableBody>
        {feedbacks.map((feedback) => (
          <TableRow key={feedback.id}>
            <TableCell>{feedback.content}</TableCell>
            <TableCell>{feedback.rating ?? ''}</TableCell>
            <TableCell>{STATUS_LABELS[feedback.status]}</TableCell>
            <TableCell>
              {feedback.category ? CATEGORY_LABELS[feedback.category] : ''}
            </TableCell>
            <TableCell>{feedback.handlingReason ?? ''}</TableCell>
            <TableCell>{problemTitle(feedback.problemId)}</TableCell>
            <TableCell>{feedback.submitterEmployeeId}</TableCell>
            <TableCell>{feedback.createdAt}</TableCell>
            <TableCell>
              <Button size="small" onClick={() => onDetail(feedback)}>
                詳細
              </Button>
              <Button size="small" onClick={() => onEdit(feedback)}>
                編集
              </Button>
            </TableCell>
          </TableRow>
        ))}
        {feedbacks.length === 0 && (
          <TableRow>
            <TableCell colSpan={9}>フィードバックはありません</TableCell>
          </TableRow>
        )}
      </TableBody>
    </Table>
  </TableContainer>
);

const CreateFeedbackDialog: React.FC<{
  open: boolean;
  content: string;
  rating: string;
  problemId: string;
  category: FeedbackCategory | '';
  issues: RegisteredIssue[];
  onClose: () => void;
  onContentChange: (value: string) => void;
  onRatingChange: (value: string) => void;
  onProblemIdChange: (value: string) => void;
  onCategoryChange: (value: FeedbackCategory | '') => void;
  onSave: () => void;
}> = ({
  open,
  content,
  rating,
  problemId,
  category,
  issues,
  onClose,
  onContentChange,
  onRatingChange,
  onProblemIdChange,
  onCategoryChange,
  onSave,
}) => (
  <Dialog open={open} onClose={onClose} fullWidth>
    <DialogTitle>フィードバックを登録</DialogTitle>
    <DialogContent>
      <TextField
        label="内容"
        value={content}
        onChange={(e) => onContentChange(e.target.value)}
        fullWidth
        required
        multiline
        rows={3}
        inputProps={{maxLength: 2000}}
        sx={{mt: 1, mb: 2}}
      />
      <TextField
        label="評価"
        value={rating}
        onChange={(e) => onRatingChange(e.target.value)}
        fullWidth
        type="number"
        sx={{mb: 2}}
      />
      <CategorySelectField
        category={category}
        onCategoryChange={onCategoryChange}
      />
      <TextField
        label="関連課題"
        value={problemId}
        onChange={(e) => onProblemIdChange(e.target.value)}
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
    <FormDialogActions
      onClose={onClose}
      onSave={onSave}
      saveDisabled={!content.trim()}
    />
  </Dialog>
);

const EditFeedbackDialog: React.FC<{
  open: boolean;
  status: FeedbackStatus;
  handlingReason: string;
  category: FeedbackCategory | '';
  onClose: () => void;
  onStatusChange: (value: FeedbackStatus) => void;
  onReasonChange: (value: string) => void;
  onCategoryChange: (value: FeedbackCategory | '') => void;
  onSave: () => void;
}> = ({open, status, handlingReason, category, onClose, onStatusChange, onReasonChange, onCategoryChange, onSave}) => (
  <Dialog open={open} onClose={onClose} fullWidth>
    <DialogTitle>フィードバックを編集</DialogTitle>
    <DialogContent>
      <StatusSelectField status={status} onStatusChange={onStatusChange} />
      <CategorySelectField
        category={category}
        onCategoryChange={onCategoryChange}
      />
      <TextField
        label="判断理由"
        value={handlingReason}
        onChange={(e) => onReasonChange(e.target.value)}
        fullWidth
        multiline
        rows={3}
        inputProps={{maxLength: 1000}}
      />
    </DialogContent>
    <FormDialogActions onClose={onClose} onSave={onSave} />
  </Dialog>
);

const FeedbackDetailDialog: React.FC<{
  feedback: Feedback | null;
  problemTitle: (problemId?: string | null) => string;
  onClose: () => void;
}> = ({feedback, problemTitle, onClose}) => (
  <Dialog open={feedback !== null} onClose={onClose} fullWidth>
    <DialogTitle>フィードバックの詳細</DialogTitle>
    <DialogContent>
      {feedback && (
        <Box>
          <Typography variant="subtitle2">内容</Typography>
          <Typography sx={{mb: 2}}>{feedback.content}</Typography>
          <Typography variant="subtitle2">評価</Typography>
          <Typography sx={{mb: 2}}>{feedback.rating ?? '未設定'}</Typography>
          <Typography variant="subtitle2">状態</Typography>
          <Typography sx={{mb: 2}}>{STATUS_LABELS[feedback.status]}</Typography>
          <Typography variant="subtitle2">分類</Typography>
          <Typography sx={{mb: 2}}>
            {feedback.category ? CATEGORY_LABELS[feedback.category] : '未設定'}
          </Typography>
          <Typography variant="subtitle2">判断理由</Typography>
          <Typography sx={{mb: 2}}>{feedback.handlingReason ?? ''}</Typography>
          <Typography variant="subtitle2">関連課題</Typography>
          <Typography sx={{mb: 2}}>{problemTitle(feedback.problemId)}</Typography>
          <Typography variant="subtitle2">提出者</Typography>
          <Typography sx={{mb: 2}}>{feedback.submitterEmployeeId}</Typography>
          <Typography variant="subtitle2">登録日時</Typography>
          <Typography sx={{mb: 2}}>{feedback.createdAt}</Typography>
          <Typography variant="subtitle2">更新日時</Typography>
          <Typography>{feedback.updatedAt}</Typography>
        </Box>
      )}
    </DialogContent>
    <DialogActions>
      <Button onClick={onClose}>閉じる</Button>
    </DialogActions>
  </Dialog>
);

interface FeedbackSectionProps {
  scrumTeamId: string;
  currentEmployeeId: string | null;
}

/**
 * フィードバックセクション（UC-BL-004 登録、UC-BL-005 更新、UC-BL-006 参照）。
 * Product Backlog 画面（SCR-010）にフィードバックの一覧と登録・編集・詳細ダイアログを表示する。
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
  const [formCategory, setFormCategory] = useState<FeedbackCategory | ''>('');
  const [editTarget, setEditTarget] = useState<Feedback | null>(null);
  const [editStatus, setEditStatus] = useState<FeedbackStatus>('NEW');
  const [editReason, setEditReason] = useState('');
  const [editCategory, setEditCategory] = useState<FeedbackCategory | ''>('');
  const [detailFeedback, setDetailFeedback] = useState<Feedback | null>(null);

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
        category: formCategory === '' ? undefined : formCategory,
        actorEmployeeId: currentEmployeeId,
      });
      setFormOpen(false);
      setFormContent('');
      setFormRating('');
      setFormProblemId('');
      setFormCategory('');
      setSuccessMessage('フィードバックを登録しました');
      await loadFeedbacks();
    } catch {
      setError('フィードバックの登録に失敗しました');
    }
  };

  const openEdit = (feedback: Feedback) => {
    setEditTarget(feedback);
    setEditStatus(feedback.status);
    setEditReason(feedback.handlingReason ?? '');
    setEditCategory(feedback.category ?? '');
  };

  const openDetail = async (feedback: Feedback) => {
    try {
      const data = await feedbackService.getFeedback(feedback.id);
      setDetailFeedback(data);
    } catch {
      setError('フィードバックの詳細の取得に失敗しました');
    }
  };

  const handleUpdate = async () => {
    if (!currentEmployeeId || !editTarget) return;
    try {
      await feedbackService.updateFeedback(editTarget.id, {
        actorEmployeeId: currentEmployeeId,
        status: editStatus,
        handlingReason: editReason === '' ? undefined : editReason,
        category: editCategory === '' ? null : editCategory,
      });
      setEditTarget(null);
      setSuccessMessage('フィードバックを更新しました');
      await loadFeedbacks();
    } catch {
      setError('フィードバックの更新に失敗しました');
    }
  };

  return (
    <Box sx={{mt: 4}}>
      <FeedbackSectionHeader onRegister={() => setFormOpen(true)} />

      <FeedbackAlerts
        error={error}
        successMessage={successMessage}
        onCloseError={() => setError(null)}
        onCloseSuccess={() => setSuccessMessage(null)}
      />

      <FeedbackTable
        feedbacks={feedbacks}
        problemTitle={problemTitle}
        onEdit={openEdit}
        onDetail={openDetail}
      />

      <CreateFeedbackDialog
        open={formOpen}
        content={formContent}
        rating={formRating}
        problemId={formProblemId}
        category={formCategory}
        issues={issues}
        onClose={() => setFormOpen(false)}
        onContentChange={setFormContent}
        onRatingChange={setFormRating}
        onProblemIdChange={setFormProblemId}
        onCategoryChange={setFormCategory}
        onSave={handleCreate}
      />

      <EditFeedbackDialog
        open={editTarget !== null}
        status={editStatus}
        handlingReason={editReason}
        category={editCategory}
        onClose={() => setEditTarget(null)}
        onStatusChange={setEditStatus}
        onReasonChange={setEditReason}
        onCategoryChange={setEditCategory}
        onSave={handleUpdate}
      />

      <FeedbackDetailDialog
        feedback={detailFeedback}
        problemTitle={problemTitle}
        onClose={() => setDetailFeedback(null)}
      />
    </Box>
  );
};

export default FeedbackSection;
