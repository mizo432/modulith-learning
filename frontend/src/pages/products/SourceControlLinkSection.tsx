import React, {useCallback, useEffect, useState} from 'react';
import {
  Box,
  Button,
  Chip,
  FormControl,
  IconButton,
  InputLabel,
  Link,
  List,
  ListItem,
  ListItemText,
  MenuItem,
  Select,
  TextField,
  Typography,
} from '@mui/material';
import DeleteIcon from '@mui/icons-material/Delete';
import sourceControlLinkService, {
  BacklogItemSourceControlLinks,
  SourceControlLinkType,
} from '../../services/sourceControlLinkService';

interface SourceControlLinkSectionProps {
  backlogItemId: string;
  actorEmployeeId: string | null;
  canEdit: boolean;
  onSuccess: (message: string) => void;
  onError: (message: string) => void;
}

/** 種別の選択肢（UC-BL-025：コミット／ブランチ／プルリクエストの3種類）。 */
const LINK_TYPE_OPTIONS: {value: SourceControlLinkType; label: string}[] = [
  {value: 'COMMIT', label: 'コミット'},
  {value: 'BRANCH', label: 'ブランチ'},
  {value: 'PULL_REQUEST', label: 'プルリクエスト'},
];

/**
 * ソース管理情報セクション（UC-BL-025）。
 * コミット・ブランチ・PRを手動登録で関連付け、一覧表示と解除ができる（Issue #828、案A）。
 * ES-03からの自動取得は #1131 で扱う。
 */
const SourceControlLinkSection: React.FC<SourceControlLinkSectionProps> = ({
  backlogItemId,
  actorEmployeeId,
  canEdit,
  onSuccess,
  onError,
}) => {
  const [links, setLinks] = useState<BacklogItemSourceControlLinks | null>(null);
  const [selectedType, setSelectedType] = useState<SourceControlLinkType>('COMMIT');
  const [identifier, setIdentifier] = useState('');
  const [url, setUrl] = useState('');
  const [title, setTitle] = useState('');

  const load = useCallback(async () => {
    if (!actorEmployeeId) {
      setLinks(null);
      return;
    }
    try {
      const data = await sourceControlLinkService.getLinks(backlogItemId, actorEmployeeId);
      setLinks(data);
    } catch {
      setLinks(null);
    }
  }, [backlogItemId, actorEmployeeId]);

  useEffect(() => {
    load();
  }, [load]);

  const handleAdd = async () => {
    if (!actorEmployeeId || identifier.trim() === '') return;
    try {
      const updated = await sourceControlLinkService.addLink(
        backlogItemId,
        selectedType,
        identifier.trim(),
        url.trim() === '' ? null : url.trim(),
        title.trim() === '' ? null : title.trim(),
        actorEmployeeId,
      );
      setLinks(updated);
      setIdentifier('');
      setUrl('');
      setTitle('');
      onSuccess('ソース管理情報を関連付けました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'ソース管理情報の関連付けに失敗しました。');
    }
  };

  const handleRemove = async (linkId: string) => {
    if (!actorEmployeeId) return;
    try {
      const updated = await sourceControlLinkService.removeLink(backlogItemId, linkId, actorEmployeeId);
      setLinks(updated);
      onSuccess('ソース管理情報の関連付けを解除しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'ソース管理情報の関連付け解除に失敗しました。');
    }
  };

  return (
    <Box sx={{mt: 3, pt: 2, borderTop: '1px solid #e0e0e0'}}>
      <Typography variant="subtitle1" gutterBottom>
        ソース管理情報
      </Typography>
      {links && links.links.length > 0 ? (
        <List dense>
          {links.links.map((link) => (
            <ListItem
              key={link.linkId}
              secondaryAction={
                canEdit ? (
                  <IconButton
                    edge="end"
                    aria-label="関連付けを解除"
                    data-testid={`remove-source-control-link-${link.linkId}`}
                    onClick={() => handleRemove(link.linkId)}
                  >
                    <DeleteIcon />
                  </IconButton>
                ) : undefined
              }
            >
              <ListItemText
                primary={
                  link.url ? (
                    <Link href={link.url} target="_blank" rel="noopener noreferrer">
                      {link.identifier}
                    </Link>
                  ) : (
                    link.identifier
                  )
                }
                secondary={link.title ?? undefined}
              />
              <Chip label={link.linkTypeLabel} size="small" sx={{mr: 1}} />
            </ListItem>
          ))}
        </List>
      ) : (
        <Typography variant="body2" color="text.secondary">
          関連付けられたソース管理情報はありません。
        </Typography>
      )}
      {canEdit && (
        <Box sx={{display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mt: 2}}>
          <FormControl size="small" sx={{minWidth: 140}}>
            <InputLabel id="source-control-link-type-select-label">種別</InputLabel>
            <Select
              labelId="source-control-link-type-select-label"
              label="種別"
              data-testid="source-control-link-type-select"
              value={selectedType}
              onChange={(e) => setSelectedType(e.target.value as SourceControlLinkType)}
            >
              {LINK_TYPE_OPTIONS.map((option) => (
                <MenuItem key={option.value} value={option.value}>
                  {option.label}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
          <TextField
            size="small"
            label="識別子"
            data-testid="source-control-link-identifier-input"
            value={identifier}
            onChange={(e) => setIdentifier(e.target.value)}
          />
          <TextField
            size="small"
            label="URL"
            data-testid="source-control-link-url-input"
            value={url}
            onChange={(e) => setUrl(e.target.value)}
          />
          <TextField
            size="small"
            label="タイトル"
            data-testid="source-control-link-title-input"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
          />
          <Button variant="contained" onClick={handleAdd} disabled={identifier.trim() === ''}>
            関連付ける
          </Button>
        </Box>
      )}
    </Box>
  );
};

export default SourceControlLinkSection;
