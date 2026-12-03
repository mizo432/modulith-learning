import React, {useEffect, useState} from 'react';
import {useNavigate, useParams} from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import featureDashboardService, {
  FeatureDashboard as DashboardData,
  FeatureDashboardEntry,
  FeatureDashboardFilter,
} from '../../services/featureDashboardService';
import {FeatureStatus} from '../../services/featureService';
import {useAuth} from '../../contexts/AuthContext';

const STATUS_COLORS: Record<FeatureStatus, 'default' | 'primary' | 'success'> = {
  PLANNED: 'default',
  IN_PROGRESS: 'primary',
  DONE: 'success',
};

/**
 * Featureダッシュボード画面（SCR-012、UC-BL-026、フィルタはUC-BL-027、レポート出力はUC-BL-029）。
 *
 * <p>開発進捗・価値の実現状況・提供準備状況は、1つの進捗率にまとめず区別して表示する（SCR-012の制約）。
 */
const FeatureDashboard: React.FC = () => {
  const {productId, scrumTeamId} = useParams<{ productId: string; scrumTeamId: string }>();
  const navigate = useNavigate();
  const auth = useAuth();
  const actorEmployeeId = auth.employeeId;

  const [dashboard, setDashboard] = useState<DashboardData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selected, setSelected] = useState<FeatureDashboardEntry | null>(null);
  const [statusFilter, setStatusFilter] = useState<FeatureStatus | ''>('');
  const [updatedFrom, setUpdatedFrom] = useState('');
  const [updatedTo, setUpdatedTo] = useState('');
  const [reportError, setReportError] = useState<string | null>(null);

  const loadDashboard = (filter: FeatureDashboardFilter) => {
    if (!scrumTeamId || !actorEmployeeId) {
      return;
    }
    setLoading(true);
    setError(null);
    setSelected(null);
    Promise.resolve()
      .then(() => featureDashboardService.getDashboard(scrumTeamId, actorEmployeeId, filter))
      .then(data => {
        setDashboard(data);
        setLoading(false);
      })
      .catch(err => {
        console.error('Failed to load feature dashboard:', err);
        setError('Featureダッシュボードの読み込みに失敗しました。');
        setLoading(false);
      });
  };

  useEffect(() => {
    loadDashboard({});
    // 初回表示時のみ読み込む（loadDashboardは再生成しない）
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scrumTeamId, actorEmployeeId]);

  const applyFilter = () => {
    const filter: FeatureDashboardFilter = {};
    if (statusFilter) {
      filter.status = statusFilter;
    }
    if (updatedFrom) {
      filter.updatedFrom = updatedFrom;
    }
    if (updatedTo) {
      filter.updatedTo = updatedTo;
    }
    loadDashboard(filter);
  };

  const downloadReport = () => {
    if (!selected || !actorEmployeeId) {
      return;
    }
    const target = selected;
    setReportError(null);
    Promise.resolve()
      .then(() => featureDashboardService.downloadProgressReport(target.featureId, actorEmployeeId))
      .then(blob => {
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = `feature-progress-report-${target.featureId}.csv`;
        anchor.click();
        URL.revokeObjectURL(url);
      })
      .catch(err => {
        console.error('Failed to download feature progress report:', err);
        setReportError('レポートの出力に失敗しました。');
      });
  };

  const clearFilter = () => {
    setStatusFilter('');
    setUpdatedFrom('');
    setUpdatedTo('');
    loadDashboard({});
  };

  if (loading) {
    return <Typography>読み込み中...</Typography>;
  }

  return (
    <Box>
      <Typography variant="h5" sx={{mb: 2}}>
        Featureダッシュボード
      </Typography>
      {error && (
        <Alert severity="error" sx={{mb: 2}}>
          {error}
        </Alert>
      )}
      <Paper data-testid="dashboard-filter" sx={{p: 2, mb: 3}}>
        <Typography variant="subtitle1" sx={{mb: 1}}>
          フィルタ
        </Typography>
        <Stack direction="row" spacing={2} sx={{flexWrap: 'wrap', alignItems: 'center'}}>
          <FormControl size="small" sx={{minWidth: 160}}>
            <InputLabel id="dashboard-status-filter-label">状態</InputLabel>
            <Select
              labelId="dashboard-status-filter-label"
              label="状態"
              value={statusFilter}
              onChange={e => setStatusFilter(e.target.value as FeatureStatus | '')}>
              <MenuItem value="">すべて</MenuItem>
              <MenuItem value="PLANNED">計画済み</MenuItem>
              <MenuItem value="IN_PROGRESS">進行中</MenuItem>
              <MenuItem value="DONE">完了</MenuItem>
            </Select>
          </FormControl>
          <TextField
            label="更新日（開始）"
            type="date"
            size="small"
            value={updatedFrom}
            onChange={e => setUpdatedFrom(e.target.value)}
            InputLabelProps={{shrink: true}}
          />
          <TextField
            label="更新日（終了）"
            type="date"
            size="small"
            value={updatedTo}
            onChange={e => setUpdatedTo(e.target.value)}
            InputLabelProps={{shrink: true}}
          />
          <Button variant="contained" onClick={applyFilter}>
            絞り込む
          </Button>
          <Button variant="outlined" onClick={clearFilter}>
            クリア
          </Button>
        </Stack>
      </Paper>
      {dashboard && (
        <>
          <Paper data-testid="dashboard-summary" sx={{p: 2, mb: 3}}>
            <Typography variant="subtitle1" sx={{mb: 1}}>
              概要
            </Typography>
            <Stack direction="row" spacing={1}>
              <Chip label={`合計 ${dashboard.totalFeatureCount}`}/>
              <Chip label={`計画済み ${dashboard.plannedFeatureCount}`}/>
              <Chip label={`進行中 ${dashboard.inProgressFeatureCount}`} color="primary"/>
              <Chip label={`完了 ${dashboard.doneFeatureCount}`} color="success"/>
            </Stack>
          </Paper>
          {dashboard.totalFeatureCount === 0 ? (
            <Typography>Featureが登録されていません。</Typography>
          ) : (
            <Box sx={{display: 'flex', flexWrap: 'wrap', gap: 2}}>
              {dashboard.features.map(feature => (
                <Box key={feature.featureId} sx={{width: {xs: '100%', md: '49%'}}}>
                  <Card
                    onClick={() => {
                      setSelected(feature);
                      setReportError(null);
                    }}
                    sx={{cursor: 'pointer'}}>
                    <CardContent>
                      <Box
                        sx={{
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                        }}>
                        <Typography variant="h6">{feature.featureName}</Typography>
                        <Chip
                          label={feature.statusLabel}
                          color={STATUS_COLORS[feature.status]}
                          size="small"
                        />
                      </Box>
                      <Divider sx={{my: 1}}/>
                      <Typography variant="subtitle2">開発進捗</Typography>
                      <Typography>{`${feature.storyCompletedCount}/${feature.storyTotalCount} 完了`}</Typography>
                      <Typography variant="body2" color="text.secondary">
                        {`進行中 ${feature.storyInProgressCount}件・未着手 ${feature.storyPendingCount}件`}
                      </Typography>
                      <Divider sx={{my: 1}}/>
                      <Typography variant="subtitle2">価値の実現状況</Typography>
                      <Typography>{feature.valueRealizationStatus}</Typography>
                      <Divider sx={{my: 1}}/>
                      <Typography variant="subtitle2">提供準備状況</Typography>
                      <Typography>{feature.releaseReadinessStatus}</Typography>
                      <Typography variant="body2" color="text.secondary">
                        {`依存関係 ${feature.dependencyCount}件（未解決 ${feature.unresolvedDependencyCount}件）`}
                      </Typography>
                    </CardContent>
                  </Card>
                </Box>
              ))}
            </Box>
          )}
          {selected && (
            <Paper data-testid="feature-detail-panel" sx={{p: 2, mt: 3}}>
              <Typography variant="h6">{`${selected.featureName} の詳細`}</Typography>
              <Divider sx={{my: 1}}/>
              <Typography variant="subtitle2">Story内訳</Typography>
              <Typography>
                {`総数 ${selected.storyTotalCount}件・完了 ${selected.storyCompletedCount}件・進行中 ${selected.storyInProgressCount}件・未着手 ${selected.storyPendingCount}件`}
              </Typography>
              <Typography variant="subtitle2" sx={{mt: 1}}>
                価値の実現状況
              </Typography>
              <Typography>{selected.valueRealizationStatus}</Typography>
              <Typography variant="subtitle2" sx={{mt: 1}}>
                提供準備状況
              </Typography>
              <Typography>{selected.releaseReadinessStatus}</Typography>
              <Typography variant="body2" color="text.secondary">
                {`依存関係 ${selected.dependencyCount}件（未解決 ${selected.unresolvedDependencyCount}件）`}
              </Typography>
              <Typography variant="body2" color="text.secondary" sx={{mt: 1}}>
                {`最終更新: ${selected.updatedAt}`}
              </Typography>
              <Button
                sx={{mt: 1}}
                onClick={() =>
                  navigate(
                    `/products/${productId}/scrum-teams/${scrumTeamId}/features/${selected.featureId}`,
                  )
                }>
                Feature詳細を見る
              </Button>
              <Button sx={{mt: 1, ml: 1}} variant="outlined" onClick={downloadReport}>
                レポートを出力
              </Button>
              {reportError && (
                <Alert severity="error" sx={{mt: 1}}>
                  {reportError}
                </Alert>
              )}
            </Paper>
          )}
        </>
      )}
    </Box>
  );
};

export default FeatureDashboard;
