import React from 'react';
import {render, screen} from '@testing-library/react';
import ChangeHistorySection from './ChangeHistorySection';
import backlogItemService from '../../services/backlogItemService';

jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    getChangeHistory: jest.fn(),
  },
}));

const statusChange = {
  id: 'history-1',
  backlogItemId: 'item-100',
  changeType: 'STATUS_CHANGE' as const,
  fromStatus: 'SUGGESTED' as const,
  toStatus: 'ACCEPTED' as const,
  previousSprintId: null,
  sprintId: null,
  actorEmployeeId: 'emp-1',
  occurredAt: '2026-12-01T10:00:00',
};

const sprintAssignment = {
  id: 'history-2',
  backlogItemId: 'item-100',
  changeType: 'SPRINT_ASSIGNMENT' as const,
  fromStatus: null,
  toStatus: null,
  previousSprintId: null,
  sprintId: 'sprint-501',
  actorEmployeeId: 'emp-2',
  occurredAt: '2026-12-01T11:00:00',
};

describe('ChangeHistorySection（UC-BL-020）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (backlogItemService.getChangeHistory as jest.Mock).mockResolvedValue([]);
  });

  test('変更履歴があるとき、一覧が表示される', async () => {
    (backlogItemService.getChangeHistory as jest.Mock).mockResolvedValue([
      sprintAssignment,
      statusChange,
    ]);
    render(<ChangeHistorySection backlogItemId="item-100" />);
    expect(await screen.findByText(/スプリント割当/)).toBeInTheDocument();
    expect(screen.getByText(/ステータス変更/)).toBeInTheDocument();
    expect(screen.getByText(/2026-12-01 11:00/)).toBeInTheDocument();
  });

  test('変更履歴がないとき、その旨が表示される', async () => {
    render(<ChangeHistorySection backlogItemId="item-100" />);
    expect(await screen.findByText('変更履歴はありません。')).toBeInTheDocument();
  });

  test('ステータス変更のとき、変更前後のステータスが表示される', async () => {
    (backlogItemService.getChangeHistory as jest.Mock).mockResolvedValue([statusChange]);
    render(<ChangeHistorySection backlogItemId="item-100" />);
    expect(await screen.findByText(/提案済み → 受入済み/)).toBeInTheDocument();
  });

  test('スプリント割当のとき、変更前後のスプリントが表示される（未割当を含む）', async () => {
    (backlogItemService.getChangeHistory as jest.Mock).mockResolvedValue([sprintAssignment]);
    render(<ChangeHistorySection backlogItemId="item-100" />);
    expect(await screen.findByText(/未割当 → sprint-501/)).toBeInTheDocument();
  });

  test('スプリント割当が解除されたとき、変更後は未割当と表示される', async () => {
    (backlogItemService.getChangeHistory as jest.Mock).mockResolvedValue([
      {...sprintAssignment, previousSprintId: 'sprint-501', sprintId: null},
    ]);
    render(<ChangeHistorySection backlogItemId="item-100" />);
    expect(await screen.findByText(/sprint-501 → 未割当/)).toBeInTheDocument();
  });
});
