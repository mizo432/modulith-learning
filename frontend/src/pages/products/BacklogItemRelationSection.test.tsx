import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import BacklogItemRelationSection from './BacklogItemRelationSection';
import backlogRelationService from '../../services/backlogRelationService';

jest.mock('../../services/backlogRelationService', () => ({
  __esModule: true,
  default: {
    getRelations: jest.fn(),
    addRelation: jest.fn(),
    removeRelation: jest.fn(),
  },
}));

const teamItems = [
  {id: 'item-100', title: '対象アイテム'},
  {id: 'item-200', title: '関連先アイテム'},
  {id: 'item-300', title: '関連元アイテム'},
];

const emptyRelations = {backlogItemId: 'item-100', relations: []};

const filledRelations = {
  backlogItemId: 'item-100',
  relations: [
    {
      relationId: 'rel-1',
      relatedItemId: 'item-200',
      relatedItemTitle: '関連先アイテム',
      relationType: 'SIMILAR',
      relationTypeLabel: '類似',
      description: '似ている',
      outgoing: true,
      createdAt: '2026-12-02T10:00:00',
    },
    {
      relationId: 'rel-2',
      relatedItemId: 'item-300',
      relatedItemTitle: '関連元アイテム',
      relationType: 'REFERENCE',
      relationTypeLabel: '参照',
      description: null,
      outgoing: false,
      createdAt: '2026-12-02T11:00:00',
    },
  ],
};

function renderSection(canEdit = true) {
  const props = {
    backlogItemId: 'item-100',
    teamItems,
    actorEmployeeId: 'emp-1',
    canEdit,
    onSuccess: jest.fn(),
    onError: jest.fn(),
  };
  render(<BacklogItemRelationSection {...props} />);
  return props;
}

describe('BacklogItemRelationSection（UC-BL-021）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  test('関連セクションを表示したとき、関連の一覧（種別と相手タイトル）が表示される', async () => {
    (backlogRelationService.getRelations as jest.Mock).mockResolvedValue(filledRelations);
    renderSection();
    expect(await screen.findByText('関連先アイテム')).toBeInTheDocument();
    expect(screen.getByText('関連元アイテム')).toBeInTheDocument();
    expect(screen.getAllByText('類似').length).toBeGreaterThan(0);
    expect(screen.getByText('参照')).toBeInTheDocument();
    expect(screen.getByText('この項目から')).toBeInTheDocument();
    expect(screen.getByText('この項目へ')).toBeInTheDocument();
  });

  test('関連が無いとき、「関連はありません」と表示される', async () => {
    (backlogRelationService.getRelations as jest.Mock).mockResolvedValue(emptyRelations);
    renderSection();
    expect(await screen.findByText('関連はありません。')).toBeInTheDocument();
  });

  test('対象と種別と説明を選んで保存したとき、関連が追加され成功が通知される', async () => {
    (backlogRelationService.getRelations as jest.Mock).mockResolvedValue(emptyRelations);
    (backlogRelationService.addRelation as jest.Mock).mockResolvedValue({
      backlogItemId: 'item-100',
      relations: [filledRelations.relations[0]],
    });
    const props = renderSection();
    const user = userEvent.setup();
    const targetSelect = await screen.findByRole('combobox', {name: /関連先の項目/});
    await user.click(targetSelect);
    await user.click(await screen.findByRole('option', {name: '関連先アイテム'}));
    const typeSelect = screen.getByRole('combobox', {name: /関連の種類/});
    await user.click(typeSelect);
    await user.click(await screen.findByRole('option', {name: '依存'}));
    await user.type(screen.getByLabelText('説明'), '似ている');
    await user.click(screen.getByRole('button', {name: '関連を追加'}));
    await waitFor(() =>
      expect(backlogRelationService.addRelation).toHaveBeenCalledWith(
        'item-100',
        'item-200',
        'DEPENDENCY',
        '似ている',
        'emp-1',
      ),
    );
    expect(await screen.findByText('関連先アイテム')).toBeInTheDocument();
    expect(props.onSuccess).toHaveBeenCalledWith('要求の関連を設定しました。');
  });

  test('削除ボタンを押したとき、その関連が一覧から消える', async () => {
    (backlogRelationService.getRelations as jest.Mock).mockResolvedValue(filledRelations);
    (backlogRelationService.removeRelation as jest.Mock).mockResolvedValue({
      backlogItemId: 'item-100',
      relations: [filledRelations.relations[1]],
    });
    const props = renderSection();
    const removeButton = await screen.findByTestId('remove-relation-rel-1');
    await userEvent.setup().click(removeButton);
    await waitFor(() =>
      expect(backlogRelationService.removeRelation).toHaveBeenCalledWith(
        'item-100',
        'rel-1',
        'emp-1',
      ),
    );
    await waitFor(() => expect(screen.queryByText('関連先アイテム')).not.toBeInTheDocument());
    expect(props.onSuccess).toHaveBeenCalledWith('要求の関連を削除しました。');
  });

  test('編集できないユーザーには追加フォームと削除ボタンが表示されない', async () => {
    (backlogRelationService.getRelations as jest.Mock).mockResolvedValue(filledRelations);
    renderSection(false);
    expect(await screen.findByText('関連先アイテム')).toBeInTheDocument();
    expect(screen.queryByRole('button', {name: '関連を追加'})).not.toBeInTheDocument();
    expect(screen.queryByTestId('remove-relation-rel-1')).not.toBeInTheDocument();
  });
});
