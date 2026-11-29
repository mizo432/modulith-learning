import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import UndecidedItemSection from './UndecidedItemSection';
import undecidedItemService from '../../services/undecidedItemService';

jest.mock('../../services/undecidedItemService', () => ({
  __esModule: true,
  default: {
    getUndecidedItems: jest.fn(),
    getUndecidedItem: jest.fn(),
    createUndecidedItem: jest.fn(),
    updateUndecidedItemStatus: jest.fn(),
  },
}));

const mockItem = {
  id: 'item-1',
  scrumTeamId: 'team-1',
  title: 'APIの認証方式',
  category: 'DESIGN' as const,
  categoryLabel: '設計',
  details: 'OAuth2かAPIキーか未定',
  status: 'UNDECIDED' as const,
  statusLabel: '未決定',
  creatorEmployeeId: 'emp-1',
  createdAt: '2026-11-29T10:00:00',
};

describe('UndecidedItemSection（UC-BL-033/035）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (undecidedItemService.getUndecidedItems as jest.Mock).mockResolvedValue([
      mockItem,
    ]);
    (undecidedItemService.createUndecidedItem as jest.Mock).mockResolvedValue(
      mockItem,
    );
    (undecidedItemService.updateUndecidedItemStatus as jest.Mock).mockResolvedValue(
      {...mockItem, status: 'DECIDED', statusLabel: '決定済み'},
    );
  });

  it('登録済みの未決定事項が一覧に表示されること', async () => {
    render(
      <UndecidedItemSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    expect(await screen.findByText('APIの認証方式')).toBeInTheDocument();
    expect(screen.getByText('設計')).toBeInTheDocument();
    expect(screen.getByText('未決定')).toBeInTheDocument();
  });

  it('タイトルとカテゴリを入力して保存したとき、登録APIが呼ばれること', async () => {
    const user = userEvent.setup();
    render(
      <UndecidedItemSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('APIの認証方式');

    await user.click(screen.getByRole('button', {name: '未決定事項を追加'}));
    await user.type(screen.getByLabelText(/タイトル/), '決済方式の選定');
    await user.click(screen.getByLabelText(/カテゴリ/));
    await user.click(screen.getByRole('option', {name: '機能'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(undecidedItemService.createUndecidedItem).toHaveBeenCalledWith({
        scrumTeamId: 'team-1',
        title: '決済方式の選定',
        category: 'FUNCTION',
        details: undefined,
        actorEmployeeId: 'emp-1',
      });
    });
  });

  it('決定ダイアログで決定内容を入力して保存したとき、状態更新APIが呼ばれること', async () => {
    const user = userEvent.setup();
    render(
      <UndecidedItemSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('APIの認証方式');

    await user.click(screen.getByRole('button', {name: '決定する'}));
    await user.type(screen.getByLabelText(/決定内容/), 'OAuth2を採用する');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(undecidedItemService.updateUndecidedItemStatus).toHaveBeenCalledWith(
        'item-1',
        {
          status: 'DECIDED',
          decisionContent: 'OAuth2を採用する',
          rejectionReason: undefined,
          actorEmployeeId: 'emp-1',
        },
      );
    });
  });

  it('決定済みの未決定事項には更新ボタンが表示されないこと', async () => {
    (undecidedItemService.getUndecidedItems as jest.Mock).mockResolvedValue([
      {
        ...mockItem,
        id: 'item-2',
        title: '決済方式の選定',
        status: 'DECIDED',
        statusLabel: '決定済み',
        decisionContent: 'Stripeを採用する',
      },
    ]);
    render(
      <UndecidedItemSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    expect(await screen.findByText('決済方式の選定')).toBeInTheDocument();
    expect(screen.getByText('Stripeを採用する')).toBeInTheDocument();
    expect(screen.queryByRole('button', {name: '決定する'})).not.toBeInTheDocument();
    expect(screen.queryByRole('button', {name: '却下する'})).not.toBeInTheDocument();
  });

  it('タイトルが未入力のとき、保存ボタンが無効になること', async () => {
    const user = userEvent.setup();
    render(
      <UndecidedItemSection scrumTeamId="team-1" currentEmployeeId="emp-1" />,
    );
    await screen.findByText('APIの認証方式');

    await user.click(screen.getByRole('button', {name: '未決定事項を追加'}));
    expect(screen.getByRole('button', {name: '保存'})).toBeDisabled();
  });
});
