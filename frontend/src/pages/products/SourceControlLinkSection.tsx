import React, {useCallback, useEffect, useState} from 'react';
import {
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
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
  SourceControlCandidate,
  SourceControlLinkType,
} from '../../services/sourceControlLinkService';
import sourceControlSettingService, {
  SourceControlRepositorySetting,
} from '../../services/sourceControlSettingService';

interface SourceControlLinkSectionProps {
  backlogItemId: string;
  scrumTeamId: string;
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
 * ES-03（GitHub）からの自動取得とリポジトリ設定は Issue #1131 で追加した。
 */
const SourceControlLinkSection: React.FC<SourceControlLinkSectionProps> = ({
  backlogItemId,
  scrumTeamId,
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
  const [setting, setSetting] = useState<SourceControlRepositorySetting | null>(null);
  const [fetchType, setFetchType] = useState<SourceControlLinkType>('COMMIT');
  const [candidates, setCandidates] = useState<SourceControlCandidate[]>([]);
  const [fetching, setFetching] = useState(false);
  const [fetchError, setFetchError] = useState<string | null>(null);
  const [settingDialogOpen, setSettingDialogOpen] = useState(false);
  const [settingOwner, setSettingOwner] = useState('');
  const [settingRepository, setSettingRepository] = useState('');
  const [settingAccessToken, setSettingAccessToken] = useState('');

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

  // リポジトリ設定の読み込み。呼び出しを非同期化し、失敗しても画面は表示し続ける（Issue #821の教訓）。
  useEffect(() => {
    if (!canEdit || !actorEmployeeId || !scrumTeamId) {
      return;
    }
    let cancelled = false;
    Promise.resolve()
      .then(() => sourceControlSettingService.getSetting(scrumTeamId, actorEmployeeId))
      .then((data) => {
        if (!cancelled) {
          setSetting(data);
        }
      })
      .catch(() => {
        // 設定が読めない場合はES-03取得を表示しない
      });
    return () => {
      cancelled = true;
    };
  }, [canEdit, actorEmployeeId, scrumTeamId]);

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

  const handleFetch = async () => {
    if (!actorEmployeeId || fetching) return;
    setFetching(true);
    setFetchError(null);
    try {
      const data = await sourceControlLinkService.fetchCandidates(backlogItemId, fetchType, actorEmployeeId);
      setCandidates(data.candidates);
    } catch (err: any) {
      setFetchError(
        err?.response?.data?.detail ??
          'ソース管理システムへの接続に失敗しました。時間をおいて再試行してください。',
      );
    } finally {
      setFetching(false);
    }
  };

  const handleLinkCandidate = async (candidate: SourceControlCandidate) => {
    if (!actorEmployeeId) return;
    try {
      const updated = await sourceControlLinkService.addLink(
        backlogItemId,
        candidate.linkType,
        candidate.identifier,
        candidate.url,
        candidate.title,
        actorEmployeeId,
      );
      setLinks(updated);
      setCandidates((prev) => prev.filter((c) => c.identifier !== candidate.identifier));
      onSuccess('ソース管理情報を関連付けました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'ソース管理情報の関連付けに失敗しました。');
    }
  };

  const handleOpenSettingDialog = () => {
    setSettingOwner(setting?.owner ?? '');
    setSettingRepository(setting?.repository ?? '');
    setSettingAccessToken('');
    setSettingDialogOpen(true);
  };

  const handleSaveSetting = async () => {
    if (!actorEmployeeId) return;
    try {
      const saved = await sourceControlSettingService.saveSetting(
        scrumTeamId,
        settingOwner.trim(),
        settingRepository.trim(),
        settingAccessToken.trim() === '' ? null : settingAccessToken.trim(),
        actorEmployeeId,
      );
      setSetting(saved);
      setSettingDialogOpen(false);
      onSuccess('リポジトリ設定を保存しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? 'リポジトリ設定の保存に失敗しました。');
    }
  };

  const settingNotConfigured = setting !== null && !setting.owner;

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
      {canEdit && (
        <Box sx={{mt: 3}}>
          <Box sx={{display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap'}}>
            <Typography variant="subtitle2">ES-03から取得</Typography>
            <Button size="small" variant="outlined" onClick={handleOpenSettingDialog}>
              リポジトリ設定
            </Button>
          </Box>
          {settingNotConfigured && (
            <Typography variant="body2" color="text.secondary" sx={{mt: 1}}>
              リポジトリ設定が未登録です。ES-03から取得するには、先にリポジトリ設定を保存してください。
            </Typography>
          )}
          <Box sx={{display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap', mt: 1}}>
            <FormControl size="small" sx={{minWidth: 140}}>
              <InputLabel id="source-control-fetch-type-select-label">取得対象</InputLabel>
              <Select
                labelId="source-control-fetch-type-select-label"
                label="取得対象"
                data-testid="source-control-fetch-type-select"
                value={fetchType}
                onChange={(e) => setFetchType(e.target.value as SourceControlLinkType)}
              >
                {LINK_TYPE_OPTIONS.map((option) => (
                  <MenuItem key={option.value} value={option.value}>
                    {option.label}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <Button
              variant="outlined"
              onClick={handleFetch}
              disabled={fetching || settingNotConfigured}
            >
              取得
            </Button>
          </Box>
          {fetchError && (
            <Box sx={{display: 'flex', alignItems: 'center', gap: 2, mt: 1}}>
              <Typography variant="body2" color="error">
                {fetchError}
              </Typography>
              <Button size="small" onClick={handleFetch} disabled={fetching}>
                再試行
              </Button>
            </Box>
          )}
          {candidates.length > 0 && (
            <List dense>
              {candidates.map((candidate) => (
                <ListItem
                  key={`${candidate.linkType}-${candidate.identifier}`}
                  secondaryAction={
                    <Button
                      size="small"
                      data-testid={`link-candidate-${candidate.identifier}`}
                      onClick={() => handleLinkCandidate(candidate)}
                    >
                      関連付ける
                    </Button>
                  }
                >
                  <ListItemText primary={candidate.identifier} secondary={candidate.title ?? undefined} />
                  <Chip label={candidate.linkTypeLabel} size="small" sx={{mr: 1}} />
                </ListItem>
              ))}
            </List>
          )}
        </Box>
      )}
      <Dialog open={settingDialogOpen} onClose={() => setSettingDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>リポジトリ設定</DialogTitle>
        <DialogContent>
          <TextField
            fullWidth
            margin="normal"
            label="オーナー"
            value={settingOwner}
            onChange={(e) => setSettingOwner(e.target.value)}
          />
          <TextField
            fullWidth
            margin="normal"
            label="リポジトリ"
            value={settingRepository}
            onChange={(e) => setSettingRepository(e.target.value)}
          />
          <TextField
            fullWidth
            margin="normal"
            label="アクセストークン"
            type="password"
            value={settingAccessToken}
            onChange={(e) => setSettingAccessToken(e.target.value)}
            helperText={
              setting?.tokenConfigured
                ? '設定済みのトークンがあります。変更する場合のみ入力してください。'
                : 'プライベートリポジトリの場合に必要です。'
            }
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSettingDialogOpen(false)}>キャンセル</Button>
          <Button
            variant="contained"
            onClick={handleSaveSetting}
            disabled={settingOwner.trim() === '' || settingRepository.trim() === ''}
          >
            保存
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default SourceControlLinkSection;
