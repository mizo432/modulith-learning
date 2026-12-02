import React, {useEffect, useState} from 'react';
import {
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
  Typography
} from '@mui/material';
import {Add as AddIcon} from '@mui/icons-material';
import personaService, {Persona} from '../../services/personaService';

const PersonaList: React.FC = () => {
  const [personas, setPersonas] = useState<Persona[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [name, setName] = useState('');
  const [userProfile, setUserProfile] = useState('');
  const [needs, setNeeds] = useState('');
  const [usageContext, setUsageContext] = useState('');
  const [assumptions, setAssumptions] = useState('');
  const [rationale, setRationale] = useState('');
  const [saving, setSaving] = useState(false);

  const fetchPersonas = async () => {
    try {
      setLoading(true);
      const data = await personaService.getPersonas();
      setPersonas(data);
      setError(null);
    } catch (err) {
      console.error('Failed to fetch personas:', err);
      setError('ペルソナの取得に失敗しました。');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchPersonas();
  }, []);

  const resetForm = () => {
    setName('');
    setUserProfile('');
    setNeeds('');
    setUsageContext('');
    setAssumptions('');
    setRationale('');
  };

  const handleCreate = async () => {
    try {
      setSaving(true);
      await personaService.createPersona({
        name,
        userProfile,
        needs: needs || undefined,
        usageContext: usageContext || undefined,
        assumptions: assumptions || undefined,
        rationale: rationale || undefined
      });
      setDialogOpen(false);
      resetForm();
      setSuccessMessage('ペルソナを作成しました。');
      setError(null);
      await fetchPersonas();
      setTimeout(() => setSuccessMessage(null), 3000);
    } catch (err) {
      console.error('Failed to create persona:', err);
      setError('ペルソナの作成に失敗しました。');
    } finally {
      setSaving(false);
    }
  };

  const formatDate = (dateString: string) => {
    const date = new Date(dateString);
    return date.toLocaleDateString('ja-JP', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit'
    });
  };

  return (
      <Box>
        <Box sx={{display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 3}}>
          <Typography variant="h4" component="h1">
            ペルソナ管理
          </Typography>
          <Button
              variant="contained"
              color="primary"
              startIcon={<AddIcon/>}
              onClick={() => setDialogOpen(true)}
          >
            ペルソナを作成
          </Button>
        </Box>

        {successMessage && (
            <Paper sx={{p: 2, mb: 3, bgcolor: 'success.light', color: 'success.contrastText'}}>
              <Typography>{successMessage}</Typography>
            </Paper>
        )}

        {error && (
            <Paper sx={{p: 2, mb: 3, bgcolor: 'error.light', color: 'error.contrastText'}}>
              <Typography>{error}</Typography>
            </Paper>
        )}

        <TableContainer component={Paper}>
          <Table>
            <TableHead>
              <TableRow>
                <TableCell>ペルソナ名</TableCell>
                <TableCell>ユーザー像</TableCell>
                <TableCell>ニーズ</TableCell>
                <TableCell>作成日時</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {loading ? (
                  <TableRow>
                    <TableCell colSpan={4} align="center">読み込み中...</TableCell>
                  </TableRow>
              ) : personas.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={4} align="center">ペルソナが登録されていません。</TableCell>
                  </TableRow>
              ) : (
                  personas.map((persona) => (
                      <TableRow key={persona.id}>
                        <TableCell>{persona.name}</TableCell>
                        <TableCell>{persona.userProfile}</TableCell>
                        <TableCell>{persona.needs || '-'}</TableCell>
                        <TableCell>{formatDate(persona.createdAt)}</TableCell>
                      </TableRow>
                  ))
              )}
            </TableBody>
          </Table>
        </TableContainer>

        <Dialog open={dialogOpen} onClose={() => setDialogOpen(false)} fullWidth maxWidth="sm">
          <DialogTitle>ペルソナを作成</DialogTitle>
          <DialogContent>
            <TextField
                label="ペルソナ名"
                value={name}
                onChange={(e) => setName(e.target.value)}
                required
                fullWidth
                margin="normal"
                inputProps={{maxLength: 255}}
            />
            <TextField
                label="ユーザー像"
                value={userProfile}
                onChange={(e) => setUserProfile(e.target.value)}
                required
                fullWidth
                margin="normal"
                multiline
                rows={3}
                inputProps={{maxLength: 1000}}
            />
            <TextField
                label="ニーズ"
                value={needs}
                onChange={(e) => setNeeds(e.target.value)}
                fullWidth
                margin="normal"
                multiline
                rows={2}
                inputProps={{maxLength: 2000}}
            />
            <TextField
                label="利用状況"
                value={usageContext}
                onChange={(e) => setUsageContext(e.target.value)}
                fullWidth
                margin="normal"
                multiline
                rows={2}
                inputProps={{maxLength: 1000}}
            />
            <TextField
                label="前提"
                value={assumptions}
                onChange={(e) => setAssumptions(e.target.value)}
                fullWidth
                margin="normal"
                multiline
                rows={2}
                inputProps={{maxLength: 1000}}
            />
            <TextField
                label="根拠"
                value={rationale}
                onChange={(e) => setRationale(e.target.value)}
                fullWidth
                margin="normal"
                multiline
                rows={2}
                inputProps={{maxLength: 1000}}
            />
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setDialogOpen(false)}>キャンセル</Button>
            <Button
                onClick={handleCreate}
                variant="contained"
                disabled={!name.trim() || !userProfile.trim() || saving}
            >
              保存
            </Button>
          </DialogActions>
        </Dialog>
      </Box>
  );
};

export default PersonaList;
