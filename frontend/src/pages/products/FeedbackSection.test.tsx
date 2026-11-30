import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import FeedbackSection from './FeedbackSection';
import feedbackService from '../../services/feedbackService';
import registeredIssueService from '../../services/registeredIssueService';

jest.mock('../../services/feedbackService', () => ({
  __esModule: true,
  default: {
    getFeedbacks: jest.fn(),
    getFeedback: jest.fn(),
    createFeedback: jest.fn(),
  },
}));

jest.mock('../../services/registeredIssueService', () => ({
  __esModule: true,
  default: {
    getRegisteredIssues: jest.fn(),
    getRegisteredIssue: jest.fn(),
    createRegisteredIssue: jest.fn(),
    updateRegisteredIssue: jest.fn(),
  },
}));

const mockFeedback = {
  id: 'fb-1',
  scrumTeamId: 'team-1',
  content: '画面の反応が遅い',
  rating: 5,
  problemId: 'issue-1',
  status: 'NEW',
  submitterEmployeeId: 'emp-1',
  createdAt: '2026-11-30T10:00:00',
};

const mockIssue = {
  id: 'issue-1',
  scrumTeamId: 'team-1',
  title: '集計作業の自動化',
  details: '手作業の集計を自動化したい',
  status: 'OPEN',
  registrantEmployeeId: 'emp-1',
  createdAt: '2026-11-30T09:00:00',
};

describe('FeedbackSection（UC-BL-004 フィードバックを登録する）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (feedbackService.getFeedbacks as jest.Mock).mockResolvedValue([mockFeedback]);
    (feedbackService.createFeedback as jest.Mock).mockResolvedValue(mockFeedback);
    (registeredIssueService.getRegisteredIssues as jest.Mock).mockResolvedValue([
      mockIssue,
    ]);
  });

  it('登録済みのフィードバックが一覧に表示されること', async () => {
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    expect(await screen.findByText('画面の反応が遅い')).toBeInTheDocument();
    expect(screen.getByText('新規')).toBeInTheDocument();
    expect(screen.getByText('5')).toBeInTheDocument();
    expect(screen.getByText('集計作業の自動化')).toBeInTheDocument();
  });

  it('内容・評価・関連課題を入力して保存したとき、登録APIが呼ばれ完了メッセージが表示されること', async () => {
    const user = userEvent.setup();
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    await screen.findByText('画面の反応が遅い');

    await user.click(screen.getByRole('button', {name: 'フィードバックを登録'}));
    await user.type(screen.getByLabelText(/内容/), '検索結果が見づらい');
    await user.type(screen.getByLabelText(/評価/), '4');
    await user.click(screen.getByLabelText(/関連課題/));
    await user.click(screen.getByRole('option', {name: '集計作業の自動化'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(feedbackService.createFeedback).toHaveBeenCalledWith({
        scrumTeamId: 'team-1',
        content: '検索結果が見づらい',
        rating: 4,
        problemId: 'issue-1',
        actorEmployeeId: 'emp-1',
      });
    });
    expect(
      await screen.findByText('フィードバックを登録しました'),
    ).toBeInTheDocument();
  });

  it('内容が未入力のとき、保存ボタンが無効になること', async () => {
    const user = userEvent.setup();
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    await screen.findByText('画面の反応が遅い');

    await user.click(screen.getByRole('button', {name: 'フィードバックを登録'}));
    await user.type(screen.getByLabelText(/評価/), '3');
    expect(screen.getByRole('button', {name: '保存'})).toBeDisabled();
  });
});
