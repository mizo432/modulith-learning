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
  TextField,
  Typography,
} from '@mui/material';
import DeleteIcon from '@mui/icons-material/Delete';
import backlogRelationService, {
  BacklogItemRelationType,
  BacklogItemRelations,
} from '../../services/backlogRelationService';
import {BacklogItem} from '../../services/backlogItemService';

interface BacklogItemRelationSectionProps {
  backlogItemId: string;
  teamItems: Pick<BacklogItem, 'id' | 'title'>[];
  actorEmployeeId: string | null;
  canEdit: boolean;
  onSuccess: (message: string) => void;
  onError: (message: string) => void;
}

/** 関連種別の選択肢（UC-BL-021 の制約：類似／参照／依存の3種類）。 */
const RELATION_TYPE_OPTIONS: {value: BacklogItemRelationType; label: string}[] = [
  {value: 'SIMILAR', label: '類似'},
  {value: 'REFERENCE', label: '参照'},
  {value: 'DEPENDENCY', label: '依存'},
];

/**
 * 要求の関連セクション（UC-BL-021）。
 * 関連（類似／参照／依存）を両方向で表示し、チームメンバーは関連の追加・削除ができる。
 * ここでの関連は記録専用で、依存関係（着手制御）とは別に併存する。
 */
const BacklogItemRelationSection: React.FC<BacklogItemRelationSectionProps> = ({
  backlogItemId,
  teamItems,
  actorEmployeeId,
  canEdit,
  onSuccess,
  onError,
}) => {
  const [relations, setRelations] = useState<BacklogItemRelations | null>(null);
  const [selectedTargetId, setSelectedTargetId] = useState('');
  const [selectedType, setSelectedType] = useState<BacklogItemRelationType>('SIMILAR');
  const [description, setDescription] = useState('');

  const load = useCallback(async () => {
    try {
      const data = await backlogRelationService.getRelations(backlogItemId);
      setRelations(data);
    } catch {
      setRelations(null);
    }
  }, [backlogItemId]);

  useEffect(() => {
    load();
  }, [load]);

  // 候補は自分自身を除いた同一チームのアイテム
  const candidates = teamItems.filter((candidate) => candidate.id !== backlogItemId);

  const handleAdd = async () => {
    if (!selectedTargetId || !actorEmployeeId) return;
    try {
      const updated = await backlogRelationService.addRelation(
        backlogItemId,
        selectedTargetId,
        selectedType,
        description.trim() === '' ? null : description,
        actorEmployeeId,
      );
      setRelations(updated);
      setSelectedTargetId('');
      setDescription('');
      onSuccess('要求の関連を設定しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? '要求の関連の設定に失敗しました。');
    }
  };

  const handleRemove = async (relationId: string) => {
    if (!actorEmployeeId) return;
    try {
      const updated = await backlogRelationService.removeRelation(
        backlogItemId,
        relationId,
        actorEmployeeId,
      );
      setRelations(updated);
      onSuccess('要求の関連を削除しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? '要求の関連の削除に失敗しました。');
    }
  };

  return (
    <Box sx={{mt: 3, pt: 2, borderTop: '1px solid #e0e0e0'}}>
      <Typography variant="subtitle1" gutterBottom>
        要求の関連
      </Typography>
      {relations && relations.relations.length > 0 ? (
        <List dense>
          {relations.relations.map((relation) => (
            <ListItem
              key={relation.relationId}
              secondaryAction={
                canEdit ? (
                  <IconButton
                    edge="end"
                    aria-label="関連を削除"
                    data-testid={`remove-relation-${relation.relationId}`}
                    onClick={() => handleRemove(relation.relationId)}
                  >
                    <DeleteIcon />
                  </IconButton>
                ) : undefined
              }
            >
              <ListItemText
                primary={relation.relatedItemTitle ?? relation.relatedItemId}
                secondary={relation.description ?? undefined}
              />
              <Chip label={relation.relationTypeLabel} size="small" sx={{mr: 1}} />
              <Chip
                label={relation.outgoing ? 'この項目から' : 'この項目へ'}
                size="small"
                variant="outlined"
              />
            </ListItem>
          ))}
        </List>
      ) : (
        <Typography variant="body2" color="text.secondary">
          関連はありません。
        </Typography>
      )}
      {canEdit && (
        <Box sx={{display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mt: 2}}>
          <FormControl size="small" sx={{minWidth: 240}}>
            <InputLabel id="relation-target-select-label">関連先の項目</InputLabel>
            <Select
              labelId="relation-target-select-label"
              label="関連先の項目"
              data-testid="relation-target-select"
              value={selectedTargetId}
              onChange={(e) => setSelectedTargetId(e.target.value)}
            >
              {candidates.map((candidate) => (
                <MenuItem key={candidate.id} value={candidate.id}>
                  {candidate.title}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
          <FormControl size="small" sx={{minWidth: 120}}>
            <InputLabel id="relation-type-select-label">関連の種類</InputLabel>
            <Select
              labelId="relation-type-select-label"
              label="関連の種類"
              data-testid="relation-type-select"
              value={selectedType}
              onChange={(e) => setSelectedType(e.target.value as BacklogItemRelationType)}
            >
              {RELATION_TYPE_OPTIONS.map((option) => (
                <MenuItem key={option.value} value={option.value}>
                  {option.label}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
          <TextField
            size="small"
            label="説明"
            data-testid="relation-description-input"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
          <Button variant="contained" onClick={handleAdd} disabled={!selectedTargetId}>
            関連を追加
          </Button>
        </Box>
      )}
    </Box>
  );
};

export default BacklogItemRelationSection;
