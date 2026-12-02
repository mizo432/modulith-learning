import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import DecisionSection from './DecisionSection';
import decisionService from '../../services/decisionService';

jest.mock('../../services/decisionService', () => ({
  __esModule: true,
  default: {
    getDecisions: jest.fn(),
    getDecision: jest.fn(),
    recordDecision: jest.fn(),
  },
}));

const mockDecision = {
  id: 'decision-1',
  scrumTeamId: 'team-1',
  content: 'APIはRESTに統一する',
  rationale: '現行はRPC形式で全てPOSTのため',
  deciderEmployeeId: 'emp-2',
  impactScope: 'API全体',
  recorderEmployeeId: 'emp-1',
  createdAt: '2026-12-02T09:00:00',
};

const candidates = [
  {employeeId: 'emp-1', label: 'PO 太郎'},
  {employeeId: 'emp-2', label: 'emp-2'},
];

describe('DecisionSection（UC-BL-022）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (decisionService.getDecisions as jest.Mock).mockResolvedValue([
      mockDecision,
    ]);
    (decisionService.recordDecision as jest.Mock).mockResolvedValue(
      mockDecision,
    );
  });

  it('記録済みの意思決定が一覧に表示されること', async () => {
    render(
      <DecisionSection
        scrumTeamId="team-1"
        currentEmployeeId="emp-1"
        isPo
        deciderCandidates={candidates}
      />,
    );
    expect(await screen.findByText('APIはRESTに統一する')).toBeInTheDocument();
    expect(screen.getByText('現行はRPC形式で全てPOSTのため')).toBeInTheDocument();
    expect(screen.getByText('API全体')).toBeInTheDocument();
    expect(screen.getByText('emp-2')).toBeInTheDocument();
  });

  it('POが内容・根拠・決定者を入力して保存したとき、記録APIが呼ばれ一覧が再読み込みされること', async () => {
    const user = userEvent.setup();
    render(
      <DecisionSection
        scrumTeamId="team-1"
        currentEmployeeId="emp-1"
        isPo
        deciderCandidates={candidates}
      />,
    );
    await screen.findByText('APIはRESTに統一する');

    await user.click(screen.getByRole('button', {name: '意思決定を記録'}));
    await user.type(screen.getByLabelText(/決定内容/), 'スプリント期間を2週間に固定する');
    await user.type(screen.getByLabelText(/根拠/), '運用の安定のため');
    await user.click(screen.getByLabelText(/決定者/));
    await user.click(screen.getByRole('option', {name: 'emp-2'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(decisionService.recordDecision).toHaveBeenCalledWith({
        scrumTeamId: 'team-1',
        content: 'スプリント期間を2週間に固定する',
        rationale: '運用の安定のため',
        deciderEmployeeId: 'emp-2',
        impactScope: undefined,
        actorEmployeeId: 'emp-1',
      });
    });
    await waitFor(() => {
      expect(decisionService.getDecisions).toHaveBeenCalledTimes(2);
    });
  });

  it('POでないとき、意思決定を記録ボタンが表示されないこと', async () => {
    render(
      <DecisionSection
        scrumTeamId="team-1"
        currentEmployeeId="emp-2"
        isPo={false}
        deciderCandidates={candidates}
      />,
    );
    expect(await screen.findByText('APIはRESTに統一する')).toBeInTheDocument();
    expect(
      screen.queryByRole('button', {name: '意思決定を記録'}),
    ).not.toBeInTheDocument();
  });

  it('決定内容が未入力のとき、保存ボタンが無効になること', async () => {
    const user = userEvent.setup();
    render(
      <DecisionSection
        scrumTeamId="team-1"
        currentEmployeeId="emp-1"
        isPo
        deciderCandidates={candidates}
      />,
    );
    await screen.findByText('APIはRESTに統一する');

    await user.click(screen.getByRole('button', {name: '意思決定を記録'}));
    expect(screen.getByRole('button', {name: '保存'})).toBeDisabled();
  });
});
