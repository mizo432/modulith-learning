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
    updateFeedback: jest.fn(),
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

  it('フィードバックの分類が一覧に表示されること', async () => {
    (feedbackService.getFeedbacks as jest.Mock).mockResolvedValue([
      {...mockFeedback, category: 'BUG_REPORT'},
    ]);
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    expect(await screen.findByText('不具合報告')).toBeInTheDocument();
  });

  it('登録ダイアログで分類を選択して保存したとき、登録APIに分類が渡ること', async () => {
    const user = userEvent.setup();
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    await screen.findByText('画面の反応が遅い');

    await user.click(screen.getByRole('button', {name: 'フィードバックを登録'}));
    await user.type(screen.getByLabelText(/内容/), '保存に失敗する');
    await user.click(screen.getByLabelText(/分類/));
    await user.click(screen.getByRole('option', {name: '不具合報告'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(feedbackService.createFeedback).toHaveBeenCalledWith(
        expect.objectContaining({category: 'BUG_REPORT'}),
      );
    });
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

describe('FeedbackSection（UC-BL-005 フィードバックを更新する）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (feedbackService.getFeedbacks as jest.Mock).mockResolvedValue([mockFeedback]);
    (feedbackService.updateFeedback as jest.Mock).mockResolvedValue({
      ...mockFeedback,
      status: 'CLASSIFIED',
      handlingReason: '次回スプリントで対応する',
    });
    (registeredIssueService.getRegisteredIssues as jest.Mock).mockResolvedValue([
      mockIssue,
    ]);
  });

  it('編集ダイアログで状態と判断理由を変更して保存したとき、更新APIが呼ばれ完了メッセージが表示されること', async () => {
    const user = userEvent.setup();
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    await screen.findByText('画面の反応が遅い');

    await user.click(screen.getByRole('button', {name: '編集'}));
    await user.click(screen.getByLabelText(/対応状況/));
    await user.click(screen.getByRole('option', {name: '分類済み'}));
    await user.type(screen.getByLabelText(/判断理由/), '次回スプリントで対応する');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(feedbackService.updateFeedback).toHaveBeenCalledWith('fb-1', {
        actorEmployeeId: 'emp-1',
        status: 'CLASSIFIED',
        handlingReason: '次回スプリントで対応する',
        category: null,
      });
    });
    expect(
      await screen.findByText('フィードバックを更新しました'),
    ).toBeInTheDocument();
  });

  it('編集ダイアログで分類を変更して保存したとき、更新APIに分類が渡ること', async () => {
    (feedbackService.getFeedbacks as jest.Mock).mockResolvedValue([
      {...mockFeedback, category: 'QUESTION'},
    ]);
    const user = userEvent.setup();
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    await screen.findByText('画面の反応が遅い');

    await user.click(screen.getByRole('button', {name: '編集'}));
    await user.click(screen.getByLabelText(/分類/));
    await user.click(screen.getByRole('option', {name: '機能要望'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(feedbackService.updateFeedback).toHaveBeenCalledWith(
        'fb-1',
        expect.objectContaining({category: 'FEATURE_REQUEST'}),
      );
    });
  });
});

describe('FeedbackSection（UC-BL-006 フィードバックを参照する）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (feedbackService.getFeedbacks as jest.Mock).mockResolvedValue([mockFeedback]);
    (feedbackService.getFeedback as jest.Mock).mockResolvedValue({
      ...mockFeedback,
      status: 'HANDLED',
      handlingReason: '対応が完了しました',
      updatedAt: '2026-11-30T12:00:00',
    });
    (registeredIssueService.getRegisteredIssues as jest.Mock).mockResolvedValue([
      mockIssue,
    ]);
  });

  it('詳細をクリックしたとき、詳細APIが呼ばれダイアログに詳細が表示されること', async () => {
    const user = userEvent.setup();
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    await screen.findByText('画面の反応が遅い');

    await user.click(screen.getByRole('button', {name: '詳細'}));

    await waitFor(() => {
      expect(feedbackService.getFeedback).toHaveBeenCalledWith('fb-1');
    });
    expect(await screen.findByText('フィードバックの詳細')).toBeInTheDocument();
    expect(screen.getByText('対応済み')).toBeInTheDocument();
    expect(screen.getByText('対応が完了しました')).toBeInTheDocument();
    expect(screen.getByText('2026-11-30T12:00:00')).toBeInTheDocument();
  });

  it('詳細の取得に失敗したとき、エラーメッセージが表示されること', async () => {
    (feedbackService.getFeedback as jest.Mock).mockRejectedValue(
      new Error('error'),
    );
    const user = userEvent.setup();
    render(<FeedbackSection scrumTeamId="team-1" currentEmployeeId="emp-1" />);
    await screen.findByText('画面の反応が遅い');

    await user.click(screen.getByRole('button', {name: '詳細'}));

    expect(
      await screen.findByText('フィードバックの詳細の取得に失敗しました'),
    ).toBeInTheDocument();
  });
});
