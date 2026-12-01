import React, {useEffect, useState} from 'react';
import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  TextField,
  Typography,
} from '@mui/material';
import backlogItemService, {AcceptanceCriterion} from '../../services/backlogItemService';

interface AcceptanceCriterionSectionProps {
  backlogItemId: string;
  actorEmployeeId: string | null;
  canEdit: boolean;
  onSuccess: (message: string) => void;
  onError: (message: string) => void;
}

/** 各条件の最大文字数（UC-BL-015）。 */
const TEXT_MAX_LENGTH = 500;

/**
 * 受入条件セクション（UC-BL-015）。
 * 定義済みの受入条件を一覧表示し、チームメンバーは条件を追加定義できる。
 * 条件名と説明は必須、各条件は500文字以内。
 */
const AcceptanceCriterionSection: React.FC<AcceptanceCriterionSectionProps> = ({
  backlogItemId,
  actorEmployeeId,
  canEdit,
  onSuccess,
  onError,
}) => {
  const [criteria, setCriteria] = useState<AcceptanceCriterion[]>([]);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [conditionName, setConditionName] = useState('');
  const [description, setDescription] = useState('');
  const [scenario, setScenario] = useState('');
  const [expectedResult, setExpectedResult] = useState('');

  useEffect(() => {
    let cancelled = false;
    // Promise.resolve() 経由で呼ぶことで、サービス側の同期例外も catch 側へ流す
    Promise.resolve()
      .then(() => backlogItemService.getAcceptanceCriteria(backlogItemId))
      .then((loaded) => {
        if (!cancelled) {
          setCriteria(loaded ?? []);
        }
      })
      .catch(() => {
        // 読み込み失敗時は空の一覧として表示する（詳細画面全体は止めない）
        if (!cancelled) {
          setCriteria([]);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [backlogItemId]);

  const openDialog = () => {
    setConditionName('');
    setDescription('');
    setScenario('');
    setExpectedResult('');
    setDialogOpen(true);
  };

  const handleDefine = async () => {
    if (!actorEmployeeId) return;
    try {
      const created = await backlogItemService.defineAcceptanceCriterion(backlogItemId, {
        conditionName,
        description,
        scenario: scenario || undefined,
        expectedResult: expectedResult || undefined,
        actorEmployeeId,
      });
      setCriteria((prev) => [...prev, created]);
      setDialogOpen(false);
      onSuccess('受入条件を定義しました。');
    } catch (err: any) {
      onError(err?.response?.data?.detail ?? '受入条件の定義に失敗しました。');
    }
  };

  return (
    <Box sx={{mt: 3, pt: 2, borderTop: '1px solid #e0e0e0'}}>
      <Typography variant="subtitle1" gutterBottom>
        受入条件
      </Typography>
      {criteria.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          受入条件は定義されていません。
        </Typography>
      ) : (
        criteria.map((criterion) => (
          <Box key={criterion.id} sx={{mt: 2}}>
            <Typography variant="body2" sx={{fontWeight: 'bold'}}>
              {criterion.conditionName}
            </Typography>
            <Typography variant="body2" sx={{whiteSpace: 'pre-wrap'}}>
              {criterion.description}
            </Typography>
            {criterion.scenario && (
              <>
                <Typography variant="body2" sx={{mt: 1}}>
                  シナリオ
                </Typography>
                <Typography variant="body2" sx={{whiteSpace: 'pre-wrap'}}>
                  {criterion.scenario}
                </Typography>
              </>
            )}
            {criterion.expectedResult && (
              <>
                <Typography variant="body2" sx={{mt: 1}}>
                  期待結果
                </Typography>
                <Typography variant="body2" sx={{whiteSpace: 'pre-wrap'}}>
                  {criterion.expectedResult}
                </Typography>
              </>
            )}
          </Box>
        ))
      )}
      {canEdit && (
        <Box sx={{mt: 2}}>
          <Button variant="contained" onClick={openDialog}>
            受入条件を定義
          </Button>
        </Box>
      )}
      <Dialog open={dialogOpen} onClose={() => setDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>受入条件を定義</DialogTitle>
        <DialogContent>
          <TextField
            label="条件名"
            value={conditionName}
            onChange={(e) => setConditionName(e.target.value)}
            required
            fullWidth
            margin="normal"
            inputProps={{maxLength: TEXT_MAX_LENGTH}}
            helperText={`${conditionName.length} / ${TEXT_MAX_LENGTH}`}
          />
          <TextField
            label="説明"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            required
            multiline
            rows={3}
            fullWidth
            margin="normal"
            inputProps={{maxLength: TEXT_MAX_LENGTH}}
            helperText={`${description.length} / ${TEXT_MAX_LENGTH}`}
          />
          <TextField
            label="シナリオ"
            value={scenario}
            onChange={(e) => setScenario(e.target.value)}
            multiline
            rows={2}
            fullWidth
            margin="normal"
            inputProps={{maxLength: TEXT_MAX_LENGTH}}
            helperText={`${scenario.length} / ${TEXT_MAX_LENGTH}`}
          />
          <TextField
            label="期待結果"
            value={expectedResult}
            onChange={(e) => setExpectedResult(e.target.value)}
            multiline
            rows={2}
            fullWidth
            margin="normal"
            inputProps={{maxLength: TEXT_MAX_LENGTH}}
            helperText={`${expectedResult.length} / ${TEXT_MAX_LENGTH}`}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDialogOpen(false)}>キャンセル</Button>
          <Button
            variant="contained"
            onClick={handleDefine}
            disabled={conditionName.trim() === '' || description.trim() === ''}
          >
            定義する
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default AcceptanceCriterionSection;
