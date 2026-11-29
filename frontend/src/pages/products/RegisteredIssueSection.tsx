import React, {useCallback, useEffect, useState} from 'react';
import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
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
} from '../../services/registeredIssueService';

interface RegisteredIssueSectionProps {
  scrumTeamId: string;
  currentEmployeeId: string | null;
}

/**
 * 課題セクション（UC-BL-001 登録）。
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
        actorEmployeeId: currentEmployeeId,
      });
      setFormOpen(false);
      setFormTitle('');
      setFormDetails('');
      setFormImpact('');
      setFormBackground('');
      setSuccessMessage('課題を登録しました');
      await loadIssues();
    } catch {
      setError('課題の登録に失敗しました');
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
            </TableRow>
          </TableHead>
          <TableBody>
            {issues.map((issue) => (
              <TableRow key={issue.id}>
                <TableCell>{issue.title}</TableCell>
                <TableCell>{issue.details}</TableCell>
                <TableCell>{issue.impact ?? ''}</TableCell>
                <TableCell>{issue.background ?? ''}</TableCell>
              </TableRow>
            ))}
            {issues.length === 0 && (
              <TableRow>
                <TableCell colSpan={4}>課題はありません</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <Dialog open={formOpen} onClose={() => setFormOpen(false)} fullWidth>
        <DialogTitle>課題を登録</DialogTitle>
        <DialogContent>
          <TextField
            label="課題名"
            value={formTitle}
            onChange={(e) => setFormTitle(e.target.value)}
            fullWidth
            required
            sx={{mt: 1, mb: 2}}
          />
          <TextField
            label="詳細"
            value={formDetails}
            onChange={(e) => setFormDetails(e.target.value)}
            fullWidth
            required
            multiline
            rows={3}
            inputProps={{maxLength: 2000}}
            sx={{mb: 2}}
          />
          <TextField
            label="影響"
            value={formImpact}
            onChange={(e) => setFormImpact(e.target.value)}
            fullWidth
            multiline
            rows={2}
            sx={{mb: 2}}
          />
          <TextField
            label="背景"
            value={formBackground}
            onChange={(e) => setFormBackground(e.target.value)}
            fullWidth
            multiline
            rows={2}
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
    </Box>
  );
};

export default RegisteredIssueSection;
