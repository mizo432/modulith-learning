import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import AcceptanceCriterionSection from './AcceptanceCriterionSection';
import backlogItemService from '../../services/backlogItemService';

jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    getAcceptanceCriteria: jest.fn(),
    defineAcceptanceCriterion: jest.fn(),
  },
}));

const criterion = {
  id: 'criterion-1',
  backlogItemId: 'item-100',
  conditionName: 'ログインできること',
  description: '正しい資格情報でログインできる',
  scenario: 'ログイン画面で資格情報を入力する',
  expectedResult: 'ホーム画面へ遷移する',
  createdAt: '2026-12-01T10:00:00',
  updatedAt: '2026-12-01T10:00:00',
};

function renderSection(overrides: Partial<React.ComponentProps<typeof AcceptanceCriterionSection>> = {}) {
  const props = {
    backlogItemId: 'item-100',
    actorEmployeeId: 'emp-1',
    canEdit: true,
    onSuccess: jest.fn(),
    onError: jest.fn(),
    ...overrides,
  };
  render(<AcceptanceCriterionSection {...props} />);
  return props;
}

describe('AcceptanceCriterionSection（UC-BL-015）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (backlogItemService.getAcceptanceCriteria as jest.Mock).mockResolvedValue([]);
  });

  test('受入条件が未定義のとき、未定義メッセージと定義ボタンが表示される', async () => {
    renderSection();
    expect(await screen.findByText('受入条件は定義されていません。')).toBeInTheDocument();
    expect(screen.getByRole('button', {name: '受入条件を定義'})).toBeInTheDocument();
  });

  test('受入条件が定義済みのとき、条件名・説明・シナリオ・期待結果が一覧表示される', async () => {
    (backlogItemService.getAcceptanceCriteria as jest.Mock).mockResolvedValue([criterion]);
    renderSection();
    expect(await screen.findByText('ログインできること')).toBeInTheDocument();
    expect(screen.getByText('正しい資格情報でログインできる')).toBeInTheDocument();
    expect(screen.getByText('ログイン画面で資格情報を入力する')).toBeInTheDocument();
    expect(screen.getByText('ホーム画面へ遷移する')).toBeInTheDocument();
  });

  test('定義ダイアログで条件名と説明を入力して保存したとき、サービスが呼ばれ成功メッセージが通知される', async () => {
    (backlogItemService.defineAcceptanceCriterion as jest.Mock).mockResolvedValue(criterion);
    const props = renderSection();
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', {name: '受入条件を定義'}));
    await user.type(screen.getByLabelText(/条件名/), 'ログインできること');
    await user.type(screen.getByLabelText(/説明/), '正しい資格情報でログインできる');
    await user.click(screen.getByRole('button', {name: '定義する'}));
    await waitFor(() =>
      expect(backlogItemService.defineAcceptanceCriterion).toHaveBeenCalledWith('item-100', {
        conditionName: 'ログインできること',
        description: '正しい資格情報でログインできる',
        scenario: undefined,
        expectedResult: undefined,
        actorEmployeeId: 'emp-1',
      }),
    );
    expect(props.onSuccess).toHaveBeenCalledWith('受入条件を定義しました。');
  });

  test('条件名が空のとき、定義するボタンが無効になる', async () => {
    renderSection();
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', {name: '受入条件を定義'}));
    await user.type(screen.getByLabelText(/説明/), '説明だけ入力');
    expect(screen.getByRole('button', {name: '定義する'})).toBeDisabled();
  });

  test('保存が失敗したとき、エラーメッセージが通知される', async () => {
    (backlogItemService.defineAcceptanceCriterion as jest.Mock).mockRejectedValue({
      response: {data: {detail: '定義に失敗しました'}},
    });
    const props = renderSection();
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', {name: '受入条件を定義'}));
    await user.type(screen.getByLabelText(/条件名/), '条件1');
    await user.type(screen.getByLabelText(/説明/), '説明1');
    await user.click(screen.getByRole('button', {name: '定義する'}));
    await waitFor(() => expect(props.onError).toHaveBeenCalledWith('定義に失敗しました'));
  });
});
