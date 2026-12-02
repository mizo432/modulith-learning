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
  Paper,
  Stack,
  Typography,
} from '@mui/material';
import featureDashboardService, {
  FeatureDashboard as DashboardData,
  FeatureDashboardEntry,
} from '../../services/featureDashboardService';
import {FeatureStatus} from '../../services/featureService';
import {useAuth} from '../../contexts/AuthContext';

const STATUS_COLORS: Record<FeatureStatus, 'default' | 'primary' | 'success'> = {
  PLANNED: 'default',
  IN_PROGRESS: 'primary',
  DONE: 'success',
};

/**
 * Featureダッシュボード画面（SCR-012、UC-BL-026）。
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

  useEffect(() => {
    if (!scrumTeamId || !actorEmployeeId) {
      return;
    }
    let cancelled = false;
    setLoading(true);
    Promise.resolve()
      .then(() => featureDashboardService.getDashboard(scrumTeamId, actorEmployeeId))
      .then(data => {
        if (!cancelled) {
          setDashboard(data);
          setLoading(false);
        }
      })
      .catch(err => {
        console.error('Failed to load feature dashboard:', err);
        if (!cancelled) {
          setError('Featureダッシュボードの読み込みに失敗しました。');
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [scrumTeamId, actorEmployeeId]);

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
                  <Card onClick={() => setSelected(feature)} sx={{cursor: 'pointer'}}>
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
            </Paper>
          )}
        </>
      )}
    </Box>
  );
};

export default FeatureDashboard;
