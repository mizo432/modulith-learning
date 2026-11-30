import React from 'react';
import {render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import RegisteredIssueSection from './RegisteredIssueSection';
import registeredIssueService from '../../services/registeredIssueService';

jest.mock('../../services/registeredIssueService', () => ({
  __esModule: true,
  default: {
    getRegisteredIssues: jest.fn(),
    getRegisteredIssue: jest.fn(),
    createRegisteredIssue: jest.fn(),
    updateRegisteredIssue: jest.fn(),
  },
}));

const mockIssue = {
  id: 'issue-1',
  scrumTeamId: 'team-1',
  title: '集計作業の自動化',
  details: '手作業の集計を自動化したい',
  impact: 'リリースが遅れる',
  background: '現行の手作業に時間がかかっている',
  status: 'OPEN',
  urgency: 'HIGH',
  registrantEmployeeId: 'emp-1',
  createdAt: '2026-11-30T10:00:00',
};

describe('RegisteredIssueSection（UC-BL-001）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (registeredIssueService.getRegisteredIssues as jest.Mock).mockResolvedValue([
      mockIssue,
    ]);
    (registeredIssueService.createRegisteredIssue as jest.Mock).mockResolvedValue(
      mockIssue,
    );
    (registeredIssueService.updateRegisteredIssue as jest.Mock).mockResolvedValue(
      mockIssue,
    );
  });

  it('登録済みの課題が一覧に表示されること', async () => {
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    expect(await screen.findByText('集計作業の自動化')).toBeInTheDocument();
    expect(screen.getByText('手作業の集計を自動化したい')).toBeInTheDocument();
    expect(screen.getByText('リリースが遅れる')).toBeInTheDocument();
  });

  it('課題名と詳細を入力して保存したとき、登録APIが呼ばれること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '課題を登録'}));
    await user.type(screen.getByLabelText(/課題名/), '検索が遅い');
    await user.type(screen.getByLabelText(/詳細/), '一覧表示に10秒かかる');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(registeredIssueService.createRegisteredIssue).toHaveBeenCalledWith({
        scrumTeamId: 'team-1',
        title: '検索が遅い',
        details: '一覧表示に10秒かかる',
        impact: undefined,
        background: undefined,
        urgency: undefined,
        actorEmployeeId: 'emp-1',
      });
    });
  });

  it('課題名が未入力のとき、保存ボタンが無効になること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '課題を登録'}));
    await user.type(screen.getByLabelText(/詳細/), '詳細だけ入力');
    expect(screen.getByRole('button', {name: '保存'})).toBeDisabled();
  });

  it('編集ボタンを押したとき、既存の値が入った編集ダイアログが開くこと', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '編集'}));
    expect(screen.getByLabelText(/課題名/)).toHaveValue('集計作業の自動化');
    expect(screen.getByLabelText(/詳細/)).toHaveValue('手作業の集計を自動化したい');
    expect(screen.getByLabelText(/影響/)).toHaveValue('リリースが遅れる');
  });

  it('編集ダイアログで保存したとき、更新APIが呼ばれること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '編集'}));
    const titleField = screen.getByLabelText(/課題名/);
    await user.clear(titleField);
    await user.type(titleField, '集計作業の自動化（改訂）');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(registeredIssueService.updateRegisteredIssue).toHaveBeenCalledWith(
        'issue-1',
        {
          title: '集計作業の自動化（改訂）',
          details: '手作業の集計を自動化したい',
          impact: 'リリースが遅れる',
          background: '現行の手作業に時間がかかっている',
          status: 'OPEN',
          urgency: 'HIGH',
          actorEmployeeId: 'emp-1',
        },
      );
    });
  });

  it('詳細が未入力のとき、保存ボタンが無効になること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '課題を登録'}));
    await user.type(screen.getByLabelText(/課題名/), '課題名だけ入力');
    expect(screen.getByRole('button', {name: '保存'})).toBeDisabled();
  });

  it('一覧に状態と緊急度のラベルが表示されること', async () => {
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    expect(await screen.findByText('未対応')).toBeInTheDocument();
    expect(screen.getByText('高')).toBeInTheDocument();
  });

  it('登録ダイアログで緊急度を選んだとき、登録APIに緊急度が渡ること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '課題を登録'}));
    await user.type(screen.getByLabelText(/課題名/), '検索が遅い');
    await user.type(screen.getByLabelText(/詳細/), '一覧表示に10秒かかる');
    await user.click(screen.getByLabelText(/緊急度/));
    await user.click(screen.getByRole('option', {name: '中'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(registeredIssueService.createRegisteredIssue).toHaveBeenCalledWith(
        expect.objectContaining({urgency: 'MEDIUM'}),
      );
    });
  });

  it('編集ダイアログで状態を変更したとき、更新APIに状態が渡ること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '編集'}));
    await user.click(screen.getByLabelText(/状態/));
    await user.click(screen.getByRole('option', {name: '対応中'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(registeredIssueService.updateRegisteredIssue).toHaveBeenCalledWith(
        'issue-1',
        expect.objectContaining({status: 'IN_PROGRESS'}),
      );
    });
  });
});

describe('RegisteredIssueSection（UC-BL-003 課題を参照する）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (registeredIssueService.getRegisteredIssues as jest.Mock).mockResolvedValue([
      mockIssue,
    ]);
    (registeredIssueService.getRegisteredIssue as jest.Mock).mockResolvedValue(
      mockIssue,
    );
  });

  it('詳細ボタンを押したとき、詳細取得APIが呼ばれ、課題の詳細ダイアログが表示されること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '詳細'}));

    await waitFor(() => {
      expect(registeredIssueService.getRegisteredIssue).toHaveBeenCalledWith(
        'issue-1',
      );
    });
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('課題の詳細')).toBeInTheDocument();
  });

  it('詳細ダイアログを表示したとき、課題名・詳細・影響・背景・状態・緊急度が表示されること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '詳細'}));

    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('集計作業の自動化')).toBeInTheDocument();
    expect(within(dialog).getByText('手作業の集計を自動化したい')).toBeInTheDocument();
    expect(within(dialog).getByText('リリースが遅れる')).toBeInTheDocument();
    expect(
      within(dialog).getByText('現行の手作業に時間がかかっている'),
    ).toBeInTheDocument();
    expect(within(dialog).getByText('未対応')).toBeInTheDocument();
    expect(within(dialog).getByText('高')).toBeInTheDocument();
  });

  it('詳細ダイアログの「閉じる」ボタンを押したとき、ダイアログが閉じること', async () => {
    const user = userEvent.setup();
    render(
      <RegisteredIssueSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('集計作業の自動化');

    await user.click(screen.getByRole('button', {name: '詳細'}));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', {name: '閉じる'}));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });
});
