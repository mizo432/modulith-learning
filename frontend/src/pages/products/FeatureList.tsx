import React, {useCallback, useEffect, useState} from 'react';
import {useNavigate, useParams} from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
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
import featureService, {Feature, FeatureStatus} from '../../services/featureService';
import scrumTeamService, {ScrumTeam} from '../../services/scrumTeamService';
import {useAuth} from '../../contexts/AuthContext';

const STATUS_COLORS: Record<FeatureStatus, 'default' | 'primary' | 'success'> = {
  PLANNED: 'default',
  IN_PROGRESS: 'primary',
  DONE: 'success',
};

const FeatureList: React.FC = () => {
  const {productId, scrumTeamId} = useParams<{ productId: string; scrumTeamId: string }>();
  const navigate = useNavigate();
  const auth = useAuth();
  const currentEmployeeId = auth.employeeId;

  const [features, setFeatures] = useState<Feature[]>([]);
  const [team, setTeam] = useState<ScrumTeam | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  // 作成・編集フォーム
  const [formOpen, setFormOpen] = useState(false);
  const [editingFeature, setEditingFeature] = useState<Feature | null>(null);
  const [formName, setFormName] = useState('');
  const [formDescription, setFormDescription] = useState('');

  // 削除確認ダイアログ
  const [deleteTarget, setDeleteTarget] = useState<Feature | null>(null);

  const loadFeatures = useCallback(async () => {
    if (!scrumTeamId) return;
    setLoading(true);
    try {
      const data = await featureService.getFeatures(scrumTeamId);
      setFeatures(data);
    } catch (err) {
      console.error('Failed to load features:', err);
      setError('フィーチャーの読み込みに失敗しました。');
    } finally {
      setLoading(false);
    }
  }, [scrumTeamId]);

  useEffect(() => {
    loadFeatures();
  }, [loadFeatures]);

  useEffect(() => {
    const loadTeam = async () => {
      if (!productId || !scrumTeamId) return;
      try {
        const data = await scrumTeamService.getScrumTeamById(productId, scrumTeamId);
        setTeam(data);
      } catch (err) {
        console.error('Failed to load scrum team:', err);
      }
    };
    loadTeam();
  }, [productId, scrumTeamId]);

  const openCreateForm = () => {
    setEditingFeature(null);
    setFormName('');
    setFormDescription('');
    setFormOpen(true);
  };

  const openEditForm = (feature: Feature) => {
    setEditingFeature(feature);
    setFormName(feature.name);
    setFormDescription(feature.description ?? '');
    setFormOpen(true);
  };

  const handleSubmitForm = async () => {
    if (!scrumTeamId || !currentEmployeeId) return;
    setError(null);
    try {
      if (editingFeature) {
        await featureService.updateFeature(editingFeature.id, {
          name: formName,
          description: formDescription || undefined,
          scrumTeamId,
          actorEmployeeId: currentEmployeeId,
        });
        setSuccessMessage('フィーチャーを更新しました。');
      } else {
        await featureService.createFeature({
          name: formName,
          description: formDescription || undefined,
          scrumTeamId,
          actorEmployeeId: currentEmployeeId,
        });
        setSuccessMessage('フィーチャーを追加しました。');
      }
      setFormOpen(false);
      await loadFeatures();
    } catch (err: any) {
      console.error('Failed to save feature:', err);
      setError(err?.response?.data?.detail ?? 'フィーチャーの保存に失敗しました。');
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget || !scrumTeamId || !currentEmployeeId) return;
    setError(null);
    try {
      await featureService.deleteFeature(deleteTarget.id, scrumTeamId, currentEmployeeId);
      setSuccessMessage('フィーチャーを削除しました。');
      setDeleteTarget(null);
      await loadFeatures();
    } catch (err: any) {
      console.error('Failed to delete feature:', err);
      setError(err?.response?.data?.detail ?? 'フィーチャーの削除に失敗しました。');
      setDeleteTarget(null);
    }
  };

  if (loading && features.length === 0) {
    return <Typography>読み込み中...</Typography>;
  }

  return (
    <Box>
      <Box sx={{display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2}}>
        <Typography variant="h5">
          フィーチャー{team ? `（${team.name}）` : ''}
        </Typography>
        <Box sx={{display: 'flex', gap: 1}}>
          <Button
            variant="outlined"
            onClick={() =>
              navigate(`/products/${productId}/scrum-teams/${scrumTeamId}/feature-dashboard`)
            }>
            ダッシュボード
          </Button>
          <Button variant="contained" onClick={openCreateForm}>
            フィーチャーを追加
          </Button>
        </Box>
      </Box>

      {error && (
        <Alert severity="error" sx={{mb: 2}} onClose={() => setError(null)}>
          {error}
        </Alert>
      )}
      {successMessage && (
        <Alert severity="success" sx={{mb: 2}} onClose={() => setSuccessMessage(null)}>
          {successMessage}
        </Alert>
      )}

      <TableContainer component={Paper}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>名前</TableCell>
              <TableCell>ステータス</TableCell>
              <TableCell>説明</TableCell>
              <TableCell>作成日時</TableCell>
              <TableCell>操作</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {features.map((feature) => (
              <TableRow key={feature.id}>
                <TableCell>
                  <Button
                    variant="text"
                    onClick={() =>
                      navigate(
                        `/products/${productId}/scrum-teams/${scrumTeamId}/features/${feature.id}`,
                      )
                    }
                  >
                    {feature.name}
                  </Button>
                </TableCell>
                <TableCell>
                  <Chip
                    label={feature.statusLabel}
                    color={STATUS_COLORS[feature.status]}
                    size="small"
                  />
                </TableCell>
                <TableCell>{feature.description ?? ''}</TableCell>
                <TableCell>
                  {feature.createdAt ? new Date(feature.createdAt).toLocaleString() : ''}
                </TableCell>
                <TableCell>
                  <Button size="small" onClick={() => openEditForm(feature)}>
                    編集
                  </Button>
                  <Button size="small" color="error" onClick={() => setDeleteTarget(feature)}>
                    削除
                  </Button>
                </TableCell>
              </TableRow>
            ))}
            {features.length === 0 && (
              <TableRow>
                <TableCell colSpan={5}>フィーチャーはありません</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <Dialog open={formOpen} onClose={() => setFormOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>{editingFeature ? 'フィーチャーを編集' : 'フィーチャーを追加'}</DialogTitle>
        <DialogContent>
          <TextField
            label="名前"
            value={formName}
            onChange={(e) => setFormName(e.target.value)}
            fullWidth
            required
            margin="normal"
          />
          <TextField
            label="説明"
            value={formDescription}
            onChange={(e) => setFormDescription(e.target.value)}
            fullWidth
            multiline
            rows={3}
            margin="normal"
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setFormOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={handleSubmitForm} disabled={!formName.trim()}>
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={!!deleteTarget} onClose={() => setDeleteTarget(null)}>
        <DialogTitle>フィーチャーを削除</DialogTitle>
        <DialogContent>
          <DialogContentText>
            「{deleteTarget?.name}」を削除しますか。バックログアイテムとの割り当ては解除されます（バックログアイテム自体は削除されません）。
          </DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeleteTarget(null)}>キャンセル</Button>
          <Button variant="contained" color="error" onClick={handleDelete}>
            削除
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default FeatureList;
