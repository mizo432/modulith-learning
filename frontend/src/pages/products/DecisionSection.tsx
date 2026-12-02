import React, {useCallback, useEffect, useState} from 'react';
import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import decisionService, {Decision} from '../../services/decisionService';

export interface DeciderCandidate {
  employeeId: string;
  label: string;
}

interface DecisionSectionProps {
  scrumTeamId: string;
  currentEmployeeId: string | null;
  isPo: boolean;
  deciderCandidates: DeciderCandidate[];
}

/**
 * 意思決定セクション（UC-BL-022 意思決定を記録する）。
 * Product Backlog 画面（SCR-010）に意思決定の一覧と、PO向けの記録ダイアログを表示する。
 */
const DecisionSection: React.FC<DecisionSectionProps> = ({
  scrumTeamId,
  currentEmployeeId,
  isPo,
  deciderCandidates,
}) => {
  const [decisions, setDecisions] = useState<Decision[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [formContent, setFormContent] = useState('');
  const [formRationale, setFormRationale] = useState('');
  const [formDecider, setFormDecider] = useState('');
  const [formImpactScope, setFormImpactScope] = useState('');

  const loadDecisions = useCallback(async () => {
    if (!scrumTeamId) return;
    try {
      const data = await decisionService.getDecisions(scrumTeamId);
      setDecisions(Array.isArray(data) ? data : []);
    } catch (err) {
      console.error('Failed to load decisions:', err);
      setError('意思決定の読み込みに失敗しました。');
    }
  }, [scrumTeamId]);

  useEffect(() => {
    loadDecisions();
  }, [loadDecisions]);

  const deciderLabel = (employeeId: string) =>
    deciderCandidates.find(c => c.employeeId === employeeId)?.label ??
    employeeId;

  const canSave =
    formContent.trim() !== '' &&
    formRationale.trim() !== '' &&
    formDecider !== '';

  const handleSave = async () => {
    if (!currentEmployeeId) return;
    setError(null);
    try {
      await decisionService.recordDecision({
        scrumTeamId,
        content: formContent,
        rationale: formRationale,
        deciderEmployeeId: formDecider,
        impactScope: formImpactScope || undefined,
        actorEmployeeId: currentEmployeeId,
      });
      setSuccessMessage('意思決定を記録しました。');
      setFormOpen(false);
      setFormContent('');
      setFormRationale('');
      setFormDecider('');
      setFormImpactScope('');
      await loadDecisions();
    } catch (err) {
      console.error('Failed to record decision:', err);
      setError('意思決定の記録に失敗しました。');
    }
  };

  return (
    <Paper sx={{p: 2, mt: 3}}>
      <Box
        sx={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          mb: 2,
        }}>
        <Typography variant="h6">意思決定</Typography>
        {isPo && (
          <Button variant="contained" onClick={() => setFormOpen(true)}>
            意思決定を記録
          </Button>
        )}
      </Box>
      {error && (
        <Alert severity="error" sx={{mb: 2}}>
          {error}
        </Alert>
      )}
      {successMessage && (
        <Alert severity="success" sx={{mb: 2}}>
          {successMessage}
        </Alert>
      )}
      <TableContainer>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>決定内容</TableCell>
              <TableCell>根拠</TableCell>
              <TableCell>決定者</TableCell>
              <TableCell>影響範囲</TableCell>
              <TableCell>記録日時</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {decisions.map(decision => (
              <TableRow key={decision.id}>
                <TableCell>{decision.content}</TableCell>
                <TableCell>{decision.rationale}</TableCell>
                <TableCell>{deciderLabel(decision.deciderEmployeeId)}</TableCell>
                <TableCell>{decision.impactScope ?? ''}</TableCell>
                <TableCell>{decision.createdAt}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>

      <Dialog
        open={formOpen}
        onClose={() => setFormOpen(false)}
        fullWidth
        maxWidth="sm">
        <DialogTitle>意思決定を記録</DialogTitle>
        <DialogContent>
          <TextField
            label="決定内容"
            fullWidth
            multiline
            rows={3}
            required
            value={formContent}
            onChange={e => setFormContent(e.target.value)}
            sx={{mt: 1}}
          />
          <TextField
            label="根拠"
            fullWidth
            multiline
            rows={3}
            required
            value={formRationale}
            onChange={e => setFormRationale(e.target.value)}
            sx={{mt: 2}}
          />
          <FormControl fullWidth required sx={{mt: 2}}>
            <InputLabel id="decision-decider-label">決定者</InputLabel>
            <Select
              labelId="decision-decider-label"
              label="決定者"
              value={formDecider}
              onChange={e => setFormDecider(e.target.value)}>
              {deciderCandidates.map(candidate => (
                <MenuItem key={candidate.employeeId} value={candidate.employeeId}>
                  {candidate.label}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
          <TextField
            label="影響範囲"
            fullWidth
            multiline
            rows={2}
            value={formImpactScope}
            onChange={e => setFormImpactScope(e.target.value)}
            sx={{mt: 2}}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setFormOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={handleSave} disabled={!canSave}>
            保存
          </Button>
        </DialogActions>
      </Dialog>
    </Paper>
  );
};

export default DecisionSection;
