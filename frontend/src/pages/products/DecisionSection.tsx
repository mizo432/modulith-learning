import React from 'react';
import {Paper, Typography} from '@mui/material';

export interface DeciderCandidate {
  employeeId: string;
  label: string;
}

interface DecisionSectionProps {
  scrumTeamId: string;
  currentEmployeeId: string | null;
  isPo: boolean;
  deciderCandidates: DeciderCandidate[];
}

/**
 * 意思決定セクション（UC-BL-022 意思決定を記録する）。
 * Product Backlog 画面（SCR-010）に意思決定の一覧と記録ダイアログを表示する。
 */
const DecisionSection: React.FC<DecisionSectionProps> = () => {
  return (
    <Paper sx={{p: 2, mt: 3}}>
      <Typography variant="h6">意思決定</Typography>
    </Paper>
  );
};

export default DecisionSection;
