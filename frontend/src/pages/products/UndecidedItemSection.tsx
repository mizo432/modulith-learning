import React, {useCallback, useEffect, useState} from 'react';
import {
  Alert,
  Box,
  Button,
  Chip,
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
import undecidedItemService, {
  UndecidedItem,
  UndecidedItemCategory,
  UndecidedItemStatus,
} from '../../services/undecidedItemService';

const CATEGORY_LABELS: Record<UndecidedItemCategory, string> = {
  FUNCTION: '機能',
  DESIGN: '設計',
  IMPLEMENTATION: '実装',
  TEST: 'テスト',
  OTHER: 'その他',
};

const STATUS_COLORS: Record<
  UndecidedItemStatus,
  'warning' | 'success' | 'error' | 'default'
> = {
  UNDECIDED: 'warning',
  DECIDED: 'success',
  REJECTED: 'error',
};

interface UndecidedItemSectionProps {
  scrumTeamId: string;
  currentEmployeeId: string | null;
}

type StatusChangeTarget = {
  item: UndecidedItem;
  status: 'DECIDED' | 'REJECTED';
};

/**
 * 未決定事項セクション（UC-BL-033 追加 / UC-BL-034 更新 / UC-BL-035 参照）。
 * Product Backlog 画面（SCR-010）に未決定事項の一覧、追加ダイアログ、状態変更ダイアログを表示する。
 */
const UndecidedItemSection: React.FC<UndecidedItemSectionProps> = ({
  scrumTeamId,
  currentEmployeeId,
}) => {
  const [items, setItems] = useState<UndecidedItem[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [formTitle, setFormTitle] = useState('');
  const [formCategory, setFormCategory] = useState<'' | UndecidedItemCategory>('');
  const [formDetails, setFormDetails] = useState('');
  const [statusTarget, setStatusTarget] = useState<StatusChangeTarget | null>(null);
  const [statusNote, setStatusNote] = useState('');

  const loadItems = useCallback(async () => {
    if (!scrumTeamId) return;
    try {
      const data = await undecidedItemService.getUndecidedItems(scrumTeamId);
      setItems(Array.isArray(data) ? data : []);
    } catch {
      setError('未決定事項の取得に失敗しました');
    }
  }, [scrumTeamId]);

  useEffect(() => {
    loadItems();
  }, [loadItems]);

  const handleCreate = async () => {
    if (!currentEmployeeId || !formCategory) return;
    try {
      await undecidedItemService.createUndecidedItem({
        scrumTeamId,
        title: formTitle,
        category: formCategory,
        details: formDetails || undefined,
        actorEmployeeId: currentEmployeeId,
      });
      setFormOpen(false);
      setFormTitle('');
      setFormCategory('');
      setFormDetails('');
      setSuccessMessage('未決定事項を登録しました');
      await loadItems();
    } catch {
      setError('未決定事項の登録に失敗しました');
    }
  };

  const openStatusDialog = (item: UndecidedItem, status: 'DECIDED' | 'REJECTED') => {
    setStatusTarget({item, status});
    setStatusNote('');
  };

  const handleStatusChange = async () => {
    if (!currentEmployeeId || !statusTarget) return;
    try {
      await undecidedItemService.updateUndecidedItemStatus(statusTarget.item.id, {
        status: statusTarget.status,
        decisionContent: statusTarget.status === 'DECIDED' ? statusNote : undefined,
        rejectionReason: statusTarget.status === 'REJECTED' ? statusNote : undefined,
        actorEmployeeId: currentEmployeeId,
      });
      setStatusTarget(null);
      setStatusNote('');
      setSuccessMessage('未決定事項の状態を更新しました');
      await loadItems();
    } catch {
      setError('未決定事項の状態更新に失敗しました');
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
        <Typography variant="h6">未決定事項</Typography>
        <Button variant="contained" onClick={() => setFormOpen(true)}>
          未決定事項を追加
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
              <TableCell>タイトル</TableCell>
              <TableCell>カテゴリ</TableCell>
              <TableCell>状態</TableCell>
              <TableCell>詳細</TableCell>
              <TableCell>決定内容／却下理由</TableCell>
              <TableCell>操作</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {items.map((item) => (
              <TableRow key={item.id}>
                <TableCell>{item.title}</TableCell>
                <TableCell>{item.categoryLabel}</TableCell>
                <TableCell>
                  <Chip
                    label={item.statusLabel}
                    color={STATUS_COLORS[item.status]}
                    size="small"
                  />
                </TableCell>
                <TableCell>{item.details ?? ''}</TableCell>
                <TableCell>
                  {item.status === 'DECIDED'
                    ? item.decisionContent ?? ''
                    : item.status === 'REJECTED'
                      ? item.rejectionReason ?? ''
                      : ''}
                </TableCell>
                <TableCell>
                  {item.status === 'UNDECIDED' && (
                    <Box sx={{display: 'flex', gap: 1}}>
                      <Button
                        size="small"
                        variant="outlined"
                        color="success"
                        onClick={() => openStatusDialog(item, 'DECIDED')}
                      >
                        決定する
                      </Button>
                      <Button
                        size="small"
                        variant="outlined"
                        color="error"
                        onClick={() => openStatusDialog(item, 'REJECTED')}
                      >
                        却下する
                      </Button>
                    </Box>
                  )}
                </TableCell>
              </TableRow>
            ))}
            {items.length === 0 && (
              <TableRow>
                <TableCell colSpan={6}>未決定事項はありません</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <Dialog open={formOpen} onClose={() => setFormOpen(false)} fullWidth>
        <DialogTitle>未決定事項を追加</DialogTitle>
        <DialogContent>
          <TextField
            label="タイトル"
            value={formTitle}
            onChange={(e) => setFormTitle(e.target.value)}
            fullWidth
            required
            sx={{mt: 1, mb: 2}}
          />
          <FormControl fullWidth required sx={{mb: 2}}>
            <InputLabel id="undecided-category-label">カテゴリ</InputLabel>
            <Select
              labelId="undecided-category-label"
              label="カテゴリ"
              value={formCategory}
              onChange={(e) =>
                setFormCategory(e.target.value as UndecidedItemCategory)
              }
            >
              {(Object.keys(CATEGORY_LABELS) as UndecidedItemCategory[]).map(
                (category) => (
                  <MenuItem key={category} value={category}>
                    {CATEGORY_LABELS[category]}
                  </MenuItem>
                ),
              )}
            </Select>
          </FormControl>
          <TextField
            label="詳細"
            value={formDetails}
            onChange={(e) => setFormDetails(e.target.value)}
            fullWidth
            multiline
            rows={3}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setFormOpen(false)}>キャンセル</Button>
          <Button
            variant="contained"
            onClick={handleCreate}
            disabled={!formTitle.trim() || !formCategory}
          >
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog
        open={!!statusTarget}
        onClose={() => setStatusTarget(null)}
        fullWidth
      >
        <DialogTitle>
          {statusTarget?.status === 'DECIDED' ? '決定する' : '却下する'}
        </DialogTitle>
        <DialogContent>
          <TextField
            label={statusTarget?.status === 'DECIDED' ? '決定内容' : '却下理由'}
            value={statusNote}
            onChange={(e) => setStatusNote(e.target.value)}
            fullWidth
            required
            multiline
            rows={3}
            sx={{mt: 1}}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setStatusTarget(null)}>キャンセル</Button>
          <Button
            variant="contained"
            onClick={handleStatusChange}
            disabled={!statusNote.trim()}
          >
            保存
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default UndecidedItemSection;
