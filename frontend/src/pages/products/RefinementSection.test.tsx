import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import RefinementSection from './RefinementSection';
import backlogItemService from '../../services/backlogItemService';

jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    completeRefinement: jest.fn(),
  },
}));

function renderSection(overrides: Partial<React.ComponentProps<typeof RefinementSection>> = {}) {
  const props = {
    backlogItemId: 'item-100',
    refinedAt: null,
    actorEmployeeId: 'emp-1',
    canEdit: true,
    onCompleted: jest.fn(),
    onSuccess: jest.fn(),
    onError: jest.fn(),
    ...overrides,
  };
  render(<RefinementSection {...props} />);
  return props;
}

describe('RefinementSection（UC-BL-018）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  test('完了済みのとき、リファインメント完了日時が表示される', () => {
    renderSection({refinedAt: '2026-12-01T21:00:00'});
    expect(screen.getByText('リファインメント完了日時: 2026-12-01 21:00')).toBeInTheDocument();
  });

  test('未実施のとき、未実施であることが表示される', () => {
    renderSection();
    expect(screen.getByText('リファインメントは未実施です。')).toBeInTheDocument();
  });

  test('リファインメントを完了したとき、サービスが呼ばれ成功が通知される', async () => {
    const updated = {id: 'item-100', refinedAt: '2026-12-01T21:00:00'};
    (backlogItemService.completeRefinement as jest.Mock).mockResolvedValue(updated);
    const props = renderSection();
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', {name: 'リファインメントを完了する'}));
    await waitFor(() =>
      expect(backlogItemService.completeRefinement).toHaveBeenCalledWith('item-100', 'emp-1'),
    );
    expect(props.onCompleted).toHaveBeenCalledWith(updated);
    expect(props.onSuccess).toHaveBeenCalledWith('リファインメントを完了しました。');
  });

  test('編集権限がないとき、完了ボタンが表示されない', () => {
    renderSection({canEdit: false});
    expect(screen.queryByRole('button', {name: 'リファインメントを完了する'})).not.toBeInTheDocument();
  });
});
