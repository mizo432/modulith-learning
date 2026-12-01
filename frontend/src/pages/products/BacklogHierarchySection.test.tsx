import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import BacklogHierarchySection from './BacklogHierarchySection';
import backlogHierarchyService from '../../services/backlogHierarchyService';

jest.mock('../../services/backlogHierarchyService', () => ({
  __esModule: true,
  default: {
    getHierarchy: jest.fn(),
    setChildren: jest.fn(),
    removeChild: jest.fn(),
  },
}));

const teamItems = [
  {id: 'item-100', title: '対象アイテム'},
  {id: 'item-10', title: '親候補アイテム'},
  {id: 'item-200', title: '子候補アイテム'},
];

const emptyHierarchy = {backlogItemId: 'item-100', parent: null, children: []};

const filledHierarchy = {
  backlogItemId: 'item-100',
  parent: {itemId: 'item-10', title: '親アイテム', level: 1},
  children: [{itemId: 'item-200', title: '子アイテム', level: 3}],
};

function renderSection() {
  const props = {
    backlogItemId: 'item-100',
    teamItems,
    actorEmployeeId: 'emp-1',
    canEdit: true,
    onSuccess: jest.fn(),
    onError: jest.fn(),
  };
  render(<BacklogHierarchySection {...props} />);
  return props;
}

describe('BacklogHierarchySection（UC-BL-011）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  test('階層を取得したとき、親と子がレベルつきで表示される', async () => {
    (backlogHierarchyService.getHierarchy as jest.Mock).mockResolvedValue(filledHierarchy);
    renderSection();
    expect(await screen.findByText('親アイテム')).toBeInTheDocument();
    expect(screen.getByText('子アイテム')).toBeInTheDocument();
    expect(screen.getByText('レベル 1')).toBeInTheDocument();
    expect(screen.getByText('レベル 3')).toBeInTheDocument();
  });

  test('親を設定したとき、親候補を親として子にこのアイテムが設定され再表示される', async () => {
    (backlogHierarchyService.getHierarchy as jest.Mock)
      .mockResolvedValueOnce(emptyHierarchy)
      .mockResolvedValue(filledHierarchy);
    (backlogHierarchyService.setChildren as jest.Mock).mockResolvedValue(emptyHierarchy);
    const props = renderSection();
    const user = userEvent.setup();
    const select = await screen.findByRole('combobox', {name: /親項目/});
    await user.click(select);
    await user.click(await screen.findByRole('option', {name: '親候補アイテム'}));
    await user.click(screen.getByRole('button', {name: '親を設定'}));
    await waitFor(() =>
      expect(backlogHierarchyService.setChildren).toHaveBeenCalledWith(
        'item-10',
        ['item-100'],
        'emp-1',
      ),
    );
    expect(await screen.findByText('親アイテム')).toBeInTheDocument();
    expect(props.onSuccess).toHaveBeenCalledWith('バックログ階層を設定しました。');
  });

  test('子を追加したとき、このアイテムを親として子が設定され一覧に反映される', async () => {
    (backlogHierarchyService.getHierarchy as jest.Mock).mockResolvedValue(emptyHierarchy);
    (backlogHierarchyService.setChildren as jest.Mock).mockResolvedValue({
      backlogItemId: 'item-100',
      parent: null,
      children: [{itemId: 'item-200', title: '子アイテム', level: 2}],
    });
    renderSection();
    const user = userEvent.setup();
    const select = await screen.findByRole('combobox', {name: /子項目/});
    await user.click(select);
    await user.click(await screen.findByRole('option', {name: '子候補アイテム'}));
    await user.click(screen.getByRole('button', {name: '子を追加'}));
    await waitFor(() =>
      expect(backlogHierarchyService.setChildren).toHaveBeenCalledWith(
        'item-100',
        ['item-200'],
        'emp-1',
      ),
    );
    expect(await screen.findByText('子アイテム')).toBeInTheDocument();
    expect(screen.getByText('レベル 2')).toBeInTheDocument();
  });

  test('子を削除したとき、親子関係が解除され一覧から消える', async () => {
    (backlogHierarchyService.getHierarchy as jest.Mock).mockResolvedValue(filledHierarchy);
    (backlogHierarchyService.removeChild as jest.Mock).mockResolvedValue({
      backlogItemId: 'item-100',
      parent: {itemId: 'item-10', title: '親アイテム', level: 1},
      children: [],
    });
    renderSection();
    const removeButton = await screen.findByTestId('remove-hierarchy-child-item-200');
    await userEvent.setup().click(removeButton);
    await waitFor(() =>
      expect(backlogHierarchyService.removeChild).toHaveBeenCalledWith(
        'item-100',
        'item-200',
        'emp-1',
      ),
    );
    await waitFor(() => expect(screen.queryByText('子アイテム')).not.toBeInTheDocument());
  });
});
