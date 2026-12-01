import React, {useCallback, useEffect, useState} from 'react';
import {
  Box,
  Button,
  Chip,
  FormControl,
  IconButton,
  InputLabel,
  List,
  ListItem,
  ListItemText,
  MenuItem,
  Select,
  Typography,
} from '@mui/material';
import DeleteIcon from '@mui/icons-material/Delete';
import backlogHierarchyService, {
  BacklogHierarchy,
} from '../../services/backlogHierarchyService';
import {BacklogItem} from '../../services/backlogItemService';

interface BacklogHierarchySectionProps {
  backlogItemId: string;
  teamItems: Pick<BacklogItem, 'id' | 'title'>[];
  actorEmployeeId: string | null;
  canEdit: boolean;
  onSuccess: (message: string) => void;
  onError: (message: string) => void;
}

/**
 * バックログ階層セクション（UC-BL-011）。
 * 親・子を表示し、チームメンバーは親の設定、子の追加・解除ができる。
 */
const BacklogHierarchySection: React.FC<BacklogHierarchySectionProps> = ({
  backlogItemId,
  teamItems,
  actorEmployeeId,
  canEdit,
  onSuccess,
  onError,
}) => {
  const [hierarchy, setHierarchy] = useState<BacklogHierarchy | null>(null);
  const [selectedParentId, setSelectedParentId] = useState('');
  const [selectedChildId, setSelectedChildId] = useState('');

  const load = useCallback(async () => {
    try {
      const data = await backlogHierarchyService.getHierarchy(backlogItemId);
      setHierarchy(data);
    } catch {
      setHierarchy(null);
    }
  }, [backlogItemId]);

  useEffect(() => {
    load();
  }, [load]);

  // 候補は自分自身・現在の親・現在の子を除いた同一チームのアイテム
  const candidates = teamItems.filter(
    (candidate) =>
      candidate.id !== backlogItemId &&
      candidate.id !== hierarchy?.parent?.itemId &&
      !hierarchy?.children.some((child) => child.itemId === candidate.id),
  );

  const handleSetParent = async () => {
    if (!selectedParentId || !actorEmployeeId) return;
    try {
      await backlogHierarchyService.setChildren(
        selectedParentId,
        [backlogItemId],
        actorEmployeeId,
      );
      setSelectedParentId('');
      await load();
      onSuccess('バックログ階層を設定しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'バックログ階層の設定に失敗しました。');
    }
  };

  const handleAddChild = async () => {
    if (!selectedChildId || !actorEmployeeId) return;
    try {
      const updated = await backlogHierarchyService.setChildren(
        backlogItemId,
        [selectedChildId],
        actorEmployeeId,
      );
      setHierarchy(updated);
      setSelectedChildId('');
      onSuccess('バックログ階層を設定しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'バックログ階層の設定に失敗しました。');
    }
  };

  const handleRemoveChild = async (childItemId: string) => {
    if (!actorEmployeeId) return;
    try {
      const updated = await backlogHierarchyService.removeChild(
        backlogItemId,
        childItemId,
        actorEmployeeId,
      );
      setHierarchy(updated);
      onSuccess('バックログ階層を解除しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'バックログ階層の解除に失敗しました。');
    }
  };

  const handleRemoveParent = async () => {
    if (!actorEmployeeId || !hierarchy?.parent) return;
    try {
      await backlogHierarchyService.removeChild(
        hierarchy.parent.itemId,
        backlogItemId,
        actorEmployeeId,
      );
      await load();
      onSuccess('バックログ階層を解除しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'バックログ階層の解除に失敗しました。');
    }
  };

  return (
    <Box sx={{mt: 3, pt: 2, borderTop: '1px solid #e0e0e0'}}>
      <Typography variant="subtitle1" gutterBottom>
        バックログ階層
      </Typography>
      <Typography variant="body2" sx={{mt: 1}}>
        親項目
      </Typography>
      {hierarchy?.parent ? (
        <List dense>
          <ListItem
            secondaryAction={
              canEdit ? (
                <IconButton
                  edge="end"
                  aria-label="親を解除"
                  data-testid="remove-hierarchy-parent"
                  onClick={handleRemoveParent}
                >
                  <DeleteIcon />
                </IconButton>
              ) : undefined
            }
          >
            <ListItemText primary={hierarchy.parent.title ?? hierarchy.parent.itemId} />
            <Chip label={`レベル ${hierarchy.parent.level}`} size="small" />
          </ListItem>
        </List>
      ) : (
        <Typography variant="body2" color="text.secondary">
          親項目はありません。
        </Typography>
      )}
      <Typography variant="body2" sx={{mt: 2}}>
        子項目
      </Typography>
      {hierarchy && hierarchy.children.length > 0 ? (
        <List dense>
          {hierarchy.children.map((child) => (
            <ListItem
              key={child.itemId}
              secondaryAction={
                canEdit ? (
                  <IconButton
                    edge="end"
                    aria-label="子を削除"
                    data-testid={`remove-hierarchy-child-${child.itemId}`}
                    onClick={() => handleRemoveChild(child.itemId)}
                  >
                    <DeleteIcon />
                  </IconButton>
                ) : undefined
              }
            >
              <ListItemText primary={child.title ?? child.itemId} />
              <Chip label={`レベル ${child.level}`} size="small" />
            </ListItem>
          ))}
        </List>
      ) : (
        <Typography variant="body2" color="text.secondary">
          子項目はありません。
        </Typography>
      )}
      {canEdit && (
        <>
          <Box sx={{display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mt: 2}}>
            <FormControl size="small" sx={{minWidth: 240}}>
              <InputLabel id="hierarchy-parent-select-label">親項目</InputLabel>
              <Select
                labelId="hierarchy-parent-select-label"
                label="親項目"
                data-testid="hierarchy-parent-select"
                value={selectedParentId}
                onChange={(e) => setSelectedParentId(e.target.value)}
              >
                {candidates.map((candidate) => (
                  <MenuItem key={candidate.id} value={candidate.id}>
                    {candidate.title}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <Button variant="contained" onClick={handleSetParent} disabled={!selectedParentId}>
              親を設定
            </Button>
          </Box>
          <Box sx={{display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mt: 2}}>
            <FormControl size="small" sx={{minWidth: 240}}>
              <InputLabel id="hierarchy-child-select-label">子項目</InputLabel>
              <Select
                labelId="hierarchy-child-select-label"
                label="子項目"
                data-testid="hierarchy-child-select"
                value={selectedChildId}
                onChange={(e) => setSelectedChildId(e.target.value)}
              >
                {candidates.map((candidate) => (
                  <MenuItem key={candidate.id} value={candidate.id}>
                    {candidate.title}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <Button variant="contained" onClick={handleAddChild} disabled={!selectedChildId}>
              子を追加
            </Button>
          </Box>
        </>
      )}
    </Box>
  );
};

export default BacklogHierarchySection;
