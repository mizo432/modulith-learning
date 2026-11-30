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
import registeredIssueService, {
  RegisteredIssue,
  RegisteredIssueStatus,
  RegisteredIssueUrgency,
} from '../../services/registeredIssueService';

const STATUS_LABELS: Record<RegisteredIssueStatus, string> = {
  OPEN: '未対応',
  IN_PROGRESS: '対応中',
  RESOLVED: '対応済み',
  REJECTED: '却下',
};

const URGENCY_LABELS: Record<RegisteredIssueUrgency, string> = {
  HIGH: '高',
  MEDIUM: '中',
  LOW: '低',
};

interface IssueFormFieldsProps {
  title: string;
  details: string;
  impact: string;
  background: string;
  onTitleChange: (value: string) => void;
  onDetailsChange: (value: string) => void;
  onImpactChange: (value: string) => void;
  onBackgroundChange: (value: string) => void;
}

/**
 * 課題の入力フィールド群（登録・編集ダイアログ共通）。
 */
const IssueFormFields: React.FC<IssueFormFieldsProps> = ({
  title,
  details,
  impact,
  background,
  onTitleChange,
  onDetailsChange,
  onImpactChange,
  onBackgroundChange,
}) => (
  <>
    <TextField
      label="課題名"
      value={title}
      onChange={(e) => onTitleChange(e.target.value)}
      fullWidth
      required
      sx={{mt: 1, mb: 2}}
    />
    <TextField
      label="詳細"
      value={details}
      onChange={(e) => onDetailsChange(e.target.value)}
      fullWidth
      required
      multiline
      rows={3}
      inputProps={{maxLength: 2000}}
      sx={{mb: 2}}
    />
    <TextField
      label="影響"
      value={impact}
      onChange={(e) => onImpactChange(e.target.value)}
      fullWidth
      multiline
      rows={2}
      sx={{mb: 2}}
    />
    <TextField
      label="背景"
      value={background}
      onChange={(e) => onBackgroundChange(e.target.value)}
      fullWidth
      multiline
      rows={2}
    />
  </>
);

interface UrgencySelectProps {
  value: '' | RegisteredIssueUrgency;
  onChange: (value: '' | RegisteredIssueUrgency) => void;
  sx?: React.ComponentProps<typeof TextField>['sx'];
}

/**
 * 緊急度セレクト（登録・編集ダイアログ共通）。
 */
const UrgencySelect: React.FC<UrgencySelectProps> = ({value, onChange, sx}) => (
  <TextField
    label="緊急度"
    value={value}
    onChange={(e) => onChange(e.target.value as '' | RegisteredIssueUrgency)}
    fullWidth
    select
    sx={sx}
  >
    <MenuItem value="">未設定</MenuItem>
    <MenuItem value="HIGH">高</MenuItem>
    <MenuItem value="MEDIUM">中</MenuItem>
    <MenuItem value="LOW">低</MenuItem>
  </TextField>
);

interface StatusSelectProps {
  value: RegisteredIssueStatus;
  onChange: (value: RegisteredIssueStatus) => void;
}

/**
 * 状態セレクト（編集ダイアログ）。
 */
const StatusSelect: React.FC<StatusSelectProps> = ({value, onChange}) => (
  <TextField
    label="状態"
    value={value}
    onChange={(e) => onChange(e.target.value as RegisteredIssueStatus)}
    fullWidth
    select
    sx={{mt: 2, mb: 2}}
  >
    <MenuItem value="OPEN">未対応</MenuItem>
    <MenuItem value="IN_PROGRESS">対応中</MenuItem>
    <MenuItem value="RESOLVED">対応済み</MenuItem>
    <MenuItem value="REJECTED">却下</MenuItem>
  </TextField>
);

interface RegisteredIssueSectionProps {
  scrumTeamId: string;
  currentEmployeeId: string | null;
}

/**
 * 課題セクション（UC-BL-001 登録、UC-BL-002 更新、UC-BL-003 参照）。状態と緊急度は #1104 で追加。
 * Product Backlog 画面（SCR-010）に課題の一覧と登録ダイアログを表示する。
 */
const RegisteredIssueSection: React.FC<RegisteredIssueSectionProps> = ({
  scrumTeamId,
  currentEmployeeId,
}) => {
  const [issues, setIssues] = useState<RegisteredIssue[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [formTitle, setFormTitle] = useState('');
  const [formDetails, setFormDetails] = useState('');
  const [formImpact, setFormImpact] = useState('');
  const [formBackground, setFormBackground] = useState('');
  const [formUrgency, setFormUrgency] = useState<'' | RegisteredIssueUrgency>('');
  const [editingIssue, setEditingIssue] = useState<RegisteredIssue | null>(null);
  const [detailIssue, setDetailIssue] = useState<RegisteredIssue | null>(null);
  const [editTitle, setEditTitle] = useState('');
  const [editDetails, setEditDetails] = useState('');
  const [editImpact, setEditImpact] = useState('');
  const [editBackground, setEditBackground] = useState('');
  const [editStatus, setEditStatus] = useState<RegisteredIssueStatus>('OPEN');
  const [editUrgency, setEditUrgency] = useState<'' | RegisteredIssueUrgency>('');

  const loadIssues = useCallback(async () => {
    if (!scrumTeamId) return;
    try {
      const data = await registeredIssueService.getRegisteredIssues(scrumTeamId);
      setIssues(Array.isArray(data) ? data : []);
    } catch {
      setError('課題の取得に失敗しました');
    }
  }, [scrumTeamId]);

  useEffect(() => {
    loadIssues();
  }, [loadIssues]);

  const handleCreate = async () => {
    if (!currentEmployeeId) return;
    try {
      await registeredIssueService.createRegisteredIssue({
        scrumTeamId,
        title: formTitle,
        details: formDetails,
        impact: formImpact || undefined,
        background: formBackground || undefined,
        urgency: formUrgency === '' ? undefined : formUrgency,
        actorEmployeeId: currentEmployeeId,
      });
      setFormOpen(false);
      setFormTitle('');
      setFormDetails('');
      setFormImpact('');
      setFormBackground('');
      setFormUrgency('');
      setSuccessMessage('課題を登録しました');
      await loadIssues();
    } catch {
      setError('課題の登録に失敗しました');
    }
  };

  const openEditDialog = (issue: RegisteredIssue) => {
    setEditingIssue(issue);
    setEditTitle(issue.title);
    setEditDetails(issue.details);
    setEditImpact(issue.impact ?? '');
    setEditBackground(issue.background ?? '');
    setEditStatus(issue.status);
    setEditUrgency(issue.urgency ?? '');
  };

  const openDetailDialog = async (issue: RegisteredIssue) => {
    try {
      const data = await registeredIssueService.getRegisteredIssue(issue.id);
      setDetailIssue(data);
    } catch {
      setError('課題の詳細の取得に失敗しました');
    }
  };

  const handleUpdate = async () => {
    if (!currentEmployeeId || !editingIssue) return;
    try {
      await registeredIssueService.updateRegisteredIssue(editingIssue.id, {
        title: editTitle,
        details: editDetails,
        impact: editImpact || undefined,
        background: editBackground || undefined,
        status: editStatus,
        urgency: editUrgency === '' ? null : editUrgency,
        actorEmployeeId: currentEmployeeId,
      });
      setEditingIssue(null);
      setSuccessMessage('課題を更新しました');
      await loadIssues();
    } catch {
      setError('課題の更新に失敗しました');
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
        <Typography variant="h6">課題</Typography>
        <Button variant="contained" onClick={() => setFormOpen(true)}>
          課題を登録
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
              <TableCell>課題名</TableCell>
              <TableCell>詳細</TableCell>
              <TableCell>影響</TableCell>
              <TableCell>背景</TableCell>
              <TableCell>状態</TableCell>
              <TableCell>緊急度</TableCell>
              <TableCell>操作</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {issues.map((issue) => (
              <TableRow key={issue.id}>
                <TableCell>{issue.title}</TableCell>
                <TableCell>{issue.details}</TableCell>
                <TableCell>{issue.impact ?? ''}</TableCell>
                <TableCell>{issue.background ?? ''}</TableCell>
                <TableCell>{STATUS_LABELS[issue.status]}</TableCell>
                <TableCell>
                  {issue.urgency ? URGENCY_LABELS[issue.urgency] : ''}
                </TableCell>
                <TableCell>
                  <Button size="small" onClick={() => openDetailDialog(issue)}>
                    詳細
                  </Button>
                  <Button size="small" onClick={() => openEditDialog(issue)}>
                    編集
                  </Button>
                </TableCell>
              </TableRow>
            ))}
            {issues.length === 0 && (
              <TableRow>
                <TableCell colSpan={7}>課題はありません</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <Dialog open={formOpen} onClose={() => setFormOpen(false)} fullWidth>
        <DialogTitle>課題を登録</DialogTitle>
        <DialogContent>
          <IssueFormFields
            title={formTitle}
            details={formDetails}
            impact={formImpact}
            background={formBackground}
            onTitleChange={setFormTitle}
            onDetailsChange={setFormDetails}
            onImpactChange={setFormImpact}
            onBackgroundChange={setFormBackground}
          />
          <UrgencySelect
            value={formUrgency}
            onChange={setFormUrgency}
            sx={{mt: 2}}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setFormOpen(false)}>キャンセル</Button>
          <Button
            variant="contained"
            onClick={handleCreate}
            disabled={!formTitle.trim() || !formDetails.trim()}
          >
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog
        open={editingIssue !== null}
        onClose={() => setEditingIssue(null)}
        fullWidth
      >
        <DialogTitle>課題を編集</DialogTitle>
        <DialogContent>
          <IssueFormFields
            title={editTitle}
            details={editDetails}
            impact={editImpact}
            background={editBackground}
            onTitleChange={setEditTitle}
            onDetailsChange={setEditDetails}
            onImpactChange={setEditImpact}
            onBackgroundChange={setEditBackground}
          />
          <StatusSelect value={editStatus} onChange={setEditStatus} />
          <UrgencySelect value={editUrgency} onChange={setEditUrgency} />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setEditingIssue(null)}>キャンセル</Button>
          <Button
            variant="contained"
            onClick={handleUpdate}
            disabled={!editTitle.trim() || !editDetails.trim()}
          >
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog
        open={detailIssue !== null}
        onClose={() => setDetailIssue(null)}
        fullWidth
      >
        <DialogTitle>課題の詳細</DialogTitle>
        <DialogContent>
          {detailIssue && (
            <Box>
              <Typography variant="subtitle2">課題名</Typography>
              <Typography sx={{mb: 2}}>{detailIssue.title}</Typography>
              <Typography variant="subtitle2">詳細</Typography>
              <Typography sx={{mb: 2}}>{detailIssue.details}</Typography>
              <Typography variant="subtitle2">影響</Typography>
              <Typography sx={{mb: 2}}>{detailIssue.impact ?? ''}</Typography>
              <Typography variant="subtitle2">背景</Typography>
              <Typography sx={{mb: 2}}>{detailIssue.background ?? ''}</Typography>
              <Typography variant="subtitle2">状態</Typography>
              <Typography sx={{mb: 2}}>
                {STATUS_LABELS[detailIssue.status]}
              </Typography>
              <Typography variant="subtitle2">緊急度</Typography>
              <Typography sx={{mb: 2}}>
                {detailIssue.urgency
                  ? URGENCY_LABELS[detailIssue.urgency]
                  : '未設定'}
              </Typography>
              <Typography variant="subtitle2">登録者</Typography>
              <Typography sx={{mb: 2}}>
                {detailIssue.registrantEmployeeId}
              </Typography>
              <Typography variant="subtitle2">登録日時</Typography>
              <Typography>{detailIssue.createdAt}</Typography>
            </Box>
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDetailIssue(null)}>閉じる</Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default RegisteredIssueSection;
