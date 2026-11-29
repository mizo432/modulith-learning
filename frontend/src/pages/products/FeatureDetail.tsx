import React, {useCallback, useEffect, useState} from 'react';
import {useNavigate, useParams} from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  FormControl,
  FormControlLabel,
  InputLabel,
  LinearProgress,
  MenuItem,
  Paper,
  Select,
  SelectChangeEvent,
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
import backlogItemService, {BacklogItem} from '../../services/backlogItemService';
import {useAuth} from '../../contexts/AuthContext';

const STATUS_COLORS: Record<FeatureStatus, 'default' | 'primary' | 'success'> = {
  PLANNED: 'default',
  IN_PROGRESS: 'primary',
  DONE: 'success',
};

const STATUS_LABELS: Record<FeatureStatus, string> = {
  PLANNED: '計画中',
  IN_PROGRESS: '進行中',
  DONE: '完了',
};

const FeatureDetail: React.FC = () => {
  const {productId, scrumTeamId, featureId} = useParams<{
    productId: string;
    scrumTeamId: string;
    featureId: string;
  }>();
  const navigate = useNavigate();
  const auth = useAuth();
  const currentEmployeeId = auth.employeeId;

  const [feature, setFeature] = useState<Feature | null>(null);
  const [teamItems, setTeamItems] = useState<BacklogItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  // 編集フォーム
  const [formOpen, setFormOpen] = useState(false);
  const [formName, setFormName] = useState('');
  const [formDescription, setFormDescription] = useState('');

  // 割当モーダル
  const [assignOpen, setAssignOpen] = useState(false);
  const [checkedItemIds, setCheckedItemIds] = useState<string[]>([]);

  // 削除確認ダイアログ
  const [deleteOpen, setDeleteOpen] = useState(false);

  const loadFeature = useCallback(async () => {
    if (!featureId || !scrumTeamId) return;
    setLoading(true);
    try {
      const [featureData, itemsData] = await Promise.all([
        featureService.getFeature(featureId),
        backlogItemService.getBacklogItemsByTeam(scrumTeamId),
      ]);
      setFeature(featureData);
      setTeamItems(itemsData);
    } catch (err) {
      console.error('Failed to load feature:', err);
      setError('フィーチャーの読み込みに失敗しました。');
    } finally {
      setLoading(false);
    }
  }, [featureId, scrumTeamId]);

  useEffect(() => {
    loadFeature();
  }, [loadFeature]);

  const assignedIds = (feature?.backlogItemIds ?? []).map((id) => String(id));
  const assignedItems = teamItems.filter((item) => assignedIds.includes(String(item.id)));
  const unassignedItems = teamItems.filter((item) => !assignedIds.includes(String(item.id)));

  const handleStatusChange = async (event: SelectChangeEvent) => {
    if (!feature || !scrumTeamId || !currentEmployeeId) return;
    const status = event.target.value as FeatureStatus;
    setError(null);
    try {
      const updated = await featureService.updateFeature(feature.id, {
        name: feature.name,
        description: feature.description,
        status,
        scrumTeamId,
        actorEmployeeId: currentEmployeeId,
      });
      setFeature({...updated, backlogItemIds: feature.backlogItemIds,
        completedStoryPoints: feature.completedStoryPoints,
        totalStoryPoints: feature.totalStoryPoints,
        progressPercentage: feature.progressPercentage});
      setSuccessMessage('ステータスを変更しました。');
    } catch (err: any) {
      console.error('Failed to change feature status:', err);
      setError(err?.response?.data?.detail ?? 'ステータスの変更に失敗しました。');
    }
  };

  const openEditForm = () => {
    if (!feature) return;
    setFormName(feature.name);
    setFormDescription(feature.description ?? '');
    setFormOpen(true);
  };

  const handleSubmitForm = async () => {
    if (!feature || !scrumTeamId || !currentEmployeeId) return;
    setError(null);
    try {
      const updated = await featureService.updateFeature(feature.id, {
        name: formName,
        description: formDescription || undefined,
        scrumTeamId,
        actorEmployeeId: currentEmployeeId,
      });
      setFeature({...updated, backlogItemIds: feature.backlogItemIds,
        completedStoryPoints: feature.completedStoryPoints,
        totalStoryPoints: feature.totalStoryPoints,
        progressPercentage: feature.progressPercentage});
      setFormOpen(false);
      setSuccessMessage('フィーチャーを更新しました。');
    } catch (err: any) {
      console.error('Failed to update feature:', err);
      setError(err?.response?.data?.detail ?? 'フィーチャーの更新に失敗しました。');
    }
  };

  const handleAssign = async () => {
    if (!feature || !scrumTeamId || !currentEmployeeId) return;
    setError(null);
    try {
      for (const itemId of checkedItemIds) {
        await featureService.assignBacklogItem(feature.id, itemId, scrumTeamId, currentEmployeeId);
      }
      setAssignOpen(false);
      setCheckedItemIds([]);
      setSuccessMessage('バックログアイテムを割り当てました。');
      await loadFeature();
    } catch (err: any) {
      console.error('Failed to assign backlog item:', err);
      setError(err?.response?.data?.detail ?? 'バックログアイテムの割り当てに失敗しました。');
    }
  };

  const handleRemove = async (item: BacklogItem) => {
    if (!feature || !scrumTeamId || !currentEmployeeId) return;
    setError(null);
    try {
      await featureService.removeBacklogItem(
        feature.id,
        String(item.id),
        scrumTeamId,
        currentEmployeeId,
      );
      setSuccessMessage('バックログアイテムの割り当てを解除しました。');
      await loadFeature();
    } catch (err: any) {
      console.error('Failed to remove backlog item:', err);
      setError(err?.response?.data?.detail ?? '割り当ての解除に失敗しました。');
    }
  };

  const handleDelete = async () => {
    if (!feature || !scrumTeamId || !currentEmployeeId) return;
    setError(null);
    try {
      await featureService.deleteFeature(feature.id, scrumTeamId, currentEmployeeId);
      navigate(`/products/${productId}/scrum-teams/${scrumTeamId}/features`);
    } catch (err: any) {
      console.error('Failed to delete feature:', err);
      setError(err?.response?.data?.detail ?? 'フィーチャーの削除に失敗しました。');
      setDeleteOpen(false);
    }
  };

  const toggleChecked = (itemId: string) => {
    setCheckedItemIds((prev) =>
      prev.includes(itemId) ? prev.filter((id) => id !== itemId) : [...prev, itemId],
    );
  };

  if (loading && !feature) {
    return <Typography>読み込み中...</Typography>;
  }

  if (!feature) {
    return (
      <Box>
        {error && <Alert severity="error">{error}</Alert>}
        <Typography>フィーチャーが見つかりません。</Typography>
      </Box>
    );
  }

  const progress = Math.round(feature.progressPercentage ?? 0);

  return (
    <Box>
      <Button
        variant="text"
        onClick={() => navigate(`/products/${productId}/scrum-teams/${scrumTeamId}/features`)}
        sx={{mb: 1}}
      >
        ← フィーチャー一覧へ戻る
      </Button>

      <Box sx={{display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2}}>
        <Typography variant="h5">{feature.name}</Typography>
        <Box>
          <Button onClick={openEditForm}>編集</Button>
          <Button color="error" onClick={() => setDeleteOpen(true)}>
            削除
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

      <Box sx={{display: 'flex', alignItems: 'center', gap: 2, mb: 2}}>
        <Chip label={feature.statusLabel} color={STATUS_COLORS[feature.status]} size="small" />
        <FormControl size="small" sx={{minWidth: 160}}>
          <InputLabel id="feature-status-label">ステータスを変更</InputLabel>
          <Select
            labelId="feature-status-label"
            label="ステータスを変更"
            value={feature.status}
            onChange={handleStatusChange}
          >
            {(Object.keys(STATUS_LABELS) as FeatureStatus[]).map((status) => (
              <MenuItem key={status} value={status}>
                {STATUS_LABELS[status]}
              </MenuItem>
            ))}
          </Select>
        </FormControl>
      </Box>

      {feature.description && (
        <Typography sx={{mb: 2}}>{feature.description}</Typography>
      )}

      <Box sx={{mb: 3}}>
        <Typography variant="subtitle1">
          進捗 {progress}%（完了 {feature.completedStoryPoints ?? 0} SP / 合計{' '}
          {feature.totalStoryPoints ?? 0} SP）
        </Typography>
        <LinearProgress variant="determinate" value={progress} sx={{height: 10, borderRadius: 5}} />
      </Box>

      <Box sx={{display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1}}>
        <Typography variant="h6">割り当て済みバックログアイテム</Typography>
        <Button variant="contained" onClick={() => setAssignOpen(true)}>
          アイテムを割り当て
        </Button>
      </Box>

      <TableContainer component={Paper}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>タイトル</TableCell>
              <TableCell>ステータス</TableCell>
              <TableCell>ストーリーポイント</TableCell>
              <TableCell>操作</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {assignedItems.map((item) => (
              <TableRow key={item.id}>
                <TableCell>
                  <Button
                    variant="text"
                    onClick={() =>
                      navigate(
                        `/products/${productId}/scrum-teams/${scrumTeamId}/backlog-items/${item.id}`,
                      )
                    }
                  >
                    {item.title}
                  </Button>
                </TableCell>
                <TableCell>{item.statusLabel}</TableCell>
                <TableCell>{item.storyPoint ?? ''}</TableCell>
                <TableCell>
                  <Button size="small" color="error" onClick={() => handleRemove(item)}>
                    解除
                  </Button>
                </TableCell>
              </TableRow>
            ))}
            {assignedItems.length === 0 && (
              <TableRow>
                <TableCell colSpan={4}>割り当て済みのアイテムはありません</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <Dialog open={formOpen} onClose={() => setFormOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>フィーチャーを編集</DialogTitle>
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

      <Dialog open={assignOpen} onClose={() => setAssignOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>バックログアイテムを割り当て</DialogTitle>
        <DialogContent>
          {unassignedItems.length === 0 ? (
            <DialogContentText>割り当て可能なアイテムはありません。</DialogContentText>
          ) : (
            unassignedItems.map((item) => (
              <Box key={item.id}>
                <FormControlLabel
                  control={
                    <Checkbox
                      checked={checkedItemIds.includes(String(item.id))}
                      onChange={() => toggleChecked(String(item.id))}
                    />
                  }
                  label={`${item.title}（${item.statusLabel}${item.storyPoint != null ? ` / ${item.storyPoint} SP` : ''}）`}
                />
              </Box>
            ))
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setAssignOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={handleAssign} disabled={checkedItemIds.length === 0}>
            割り当て
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={deleteOpen} onClose={() => setDeleteOpen(false)}>
        <DialogTitle>フィーチャーを削除</DialogTitle>
        <DialogContent>
          <DialogContentText>
            「{feature.name}」を削除しますか。バックログアイテムとの割り当ては解除されます（バックログアイテム自体は削除されません）。
          </DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeleteOpen(false)}>キャンセル</Button>
          <Button variant="contained" color="error" onClick={handleDelete}>
            削除
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default FeatureDetail;
