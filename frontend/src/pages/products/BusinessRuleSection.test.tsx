import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import BusinessRuleSection from './BusinessRuleSection';
import backlogItemService from '../../services/backlogItemService';

jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    registerBusinessRule: jest.fn(),
  },
}));

function renderSection(overrides: Partial<React.ComponentProps<typeof BusinessRuleSection>> = {}) {
  const props = {
    backlogItemId: 'item-100',
    businessRuleContent: null,
    businessRuleException: null,
    businessRuleAcceptanceCriteria: null,
    actorEmployeeId: 'emp-1',
    canEdit: true,
    onRegistered: jest.fn(),
    onSuccess: jest.fn(),
    onError: jest.fn(),
    ...overrides,
  };
  render(<BusinessRuleSection {...props} />);
  return props;
}

describe('BusinessRuleSection（UC-BL-014）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  test('登録済みのとき、内容・例外・受入条件が表示される', () => {
    renderSection({
      businessRuleContent: '注文は在庫がある場合のみ確定する',
      businessRuleException: '在庫切れの場合は予約注文とする',
      businessRuleAcceptanceCriteria: '在庫連動のテストが通ること',
    });
    expect(screen.getByText('注文は在庫がある場合のみ確定する')).toBeInTheDocument();
    expect(screen.getByText('在庫切れの場合は予約注文とする')).toBeInTheDocument();
    expect(screen.getByText('在庫連動のテストが通ること')).toBeInTheDocument();
  });

  test('未登録のとき、未登録であることが表示される', () => {
    renderSection();
    expect(screen.getByText('業務ルールは登録されていません。')).toBeInTheDocument();
  });

  test('業務ルールを登録したとき、サービスが呼ばれ成功が通知される', async () => {
    const updated = {
      id: 'item-100',
      businessRuleContent: '入力した業務ルール',
      businessRuleException: null,
      businessRuleAcceptanceCriteria: null,
    };
    (backlogItemService.registerBusinessRule as jest.Mock).mockResolvedValue(updated);
    const props = renderSection();
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', {name: '業務ルールを登録'}));
    await user.type(screen.getByLabelText(/内容/), '入力した業務ルール');
    await user.click(screen.getByRole('button', {name: '登録する'}));
    await waitFor(() =>
      expect(backlogItemService.registerBusinessRule).toHaveBeenCalledWith('item-100', {
        content: '入力した業務ルール',
        exception: undefined,
        acceptanceCriteria: undefined,
        actorEmployeeId: 'emp-1',
      }),
    );
    expect(props.onRegistered).toHaveBeenCalledWith(updated);
    expect(props.onSuccess).toHaveBeenCalledWith('業務ルールを登録しました。');
  });

  test('内容が空のとき、登録するボタンが無効である', async () => {
    renderSection();
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', {name: '業務ルールを登録'}));
    expect(screen.getByRole('button', {name: '登録する'})).toBeDisabled();
  });

  test('編集権限がないとき、登録ボタンが表示されない', () => {
    renderSection({canEdit: false});
    expect(screen.queryByRole('button', {name: '業務ルールを登録'})).not.toBeInTheDocument();
  });
});
