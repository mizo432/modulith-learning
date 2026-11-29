import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import userEvent from '@testing-library/user-event';
import BacklogItemDetail from './BacklogItemDetail';
import backlogItemService from '../../services/backlogItemService';
import scrumTeamService from '../../services/scrumTeamService';

jest.mock('react-router-dom', () => ({
  ...jest.requireActual('react-router-dom'),
  useParams: () => ({
    productId: 'product-1',
    scrumTeamId: 'team-1',
    backlogItemId: 'item-100',
  }),
  useNavigate: () => jest.fn(),
}));

const mockUseAuth = jest.fn();
jest.mock('../../contexts/AuthContext', () => ({
  ...jest.requireActual('../../contexts/AuthContext'),
  useAuth: () => mockUseAuth(),
}));

const defaultAuthMock = {
  isAuthenticated: true,
  username: 'テストユーザー',
  isAdmin: false,
  isFirstLogin: false,
  employeeId: 'emp-1',
  login: jest.fn(),
  logout: jest.fn(),
  setFirstLogin: jest.fn(),
};

function setAuthMock(overrides = {}) {
  mockUseAuth.mockReturnValue({...defaultAuthMock, ...overrides});
}

jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    getBacklogItem: jest.fn(),
    getComments: jest.fn(),
    addComment: jest.fn(),
    updateBacklogItem: jest.fn(),
    updateComment: jest.fn(),
    deleteComment: jest.fn(),
    estimateBacklogItem: jest.fn(),
    changeStatus: jest.fn(),
    getAssignableSprints: jest.fn(),
    assignSprint: jest.fn(),
    unassignSprint: jest.fn(),
    getAttachments: jest.fn(),
    uploadAttachment: jest.fn(),
    deleteAttachment: jest.fn(),
    downloadAttachment: jest.fn(),
    getBacklogItemsByTeam: jest.fn(),
    getDependencies: jest.fn(),
    addDependency: jest.fn(),
    removeDependency: jest.fn(),
    splitBacklogItem: jest.fn(),
  },
  BacklogItemStatus: {
    SUGGESTED: 'SUGGESTED',
    ACCEPTED: 'ACCEPTED',
    FROZEN: 'FROZEN',
    READY: 'READY',
    ESTIMATED: 'ESTIMATED',
  },
}));

jest.mock('../../services/scrumTeamService', () => ({
  __esModule: true,
  default: {
    getScrumTeamById: jest.fn(),
  },
}));

jest.mock('../../services/sprintService', () => ({
  __esModule: true,
  default: {
    getSprintCapacity: jest.fn(),
  },
}));

jest.mock('../../contexts/ToastContext', () => ({
  useToast: () => ({showToast: jest.fn()}),
}));

const mockTeam = {
  id: 'team-1',
  productId: 'product-1',
  name: 'テストチーム',
  poEmployeeId: 'emp-1',
  smEmployeeId: 'emp-2',
  memberEmployeeIds: ['emp-1', 'emp-2', 'emp-3'],
};

const mockItem13 = {
  id: 'item-100',
  scrumTeamId: 'team-1',
  title: '大きなアイテム',
  description: 'テスト説明',
  status: 'ESTIMATED',
  statusLabel: '見積もり済み',
  priority: 1,
  creatorName: 'テストユーザー',
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T01:00:00Z',
  value: 50,
  storyPoint: 13,
};

const renderDetail = () => {
  return render(
    <MemoryRouter
      initialEntries={['/products/product-1/scrum-teams/team-1/backlog-items/item-100']}
    >
      <Routes>
        <Route
          path="/products/:productId/scrum-teams/:scrumTeamId/backlog-items/:backlogItemId"
          element={<BacklogItemDetail />}
        />
      </Routes>
    </MemoryRouter>,
  );
};

describe('BacklogItemDetail 分割（Issue #521）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    setAuthMock();
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
    (backlogItemService.getBacklogItem as jest.Mock).mockResolvedValue(mockItem13);
    (backlogItemService.getComments as jest.Mock).mockResolvedValue([]);
    (backlogItemService.getDependencies as jest.Mock).mockResolvedValue({
      backlogItemId: 'item-100',
      dependencies: [],
      dependents: [],
      dependenciesSatisfied: true,
      unmetDependencyCount: 0,
    });
    (backlogItemService.getAttachments as jest.Mock).mockResolvedValue([]);
    (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([]);
    (backlogItemService.getAssignableSprints as jest.Mock).mockResolvedValue([]);
  });

  it('POでStoryPoint13以上のアイテムを開いたとき、分割ボタンが表示される', async () => {
    renderDetail();

    expect(await screen.findByRole('button', {name: '分割する'})).toBeInTheDocument();
  });

  it('StoryPoint13未満のアイテムを開いたとき、分割ボタンが表示されない', async () => {
    (backlogItemService.getBacklogItem as jest.Mock).mockResolvedValue({
      ...mockItem13,
      storyPoint: 8,
    });

    renderDetail();
    await screen.findByText('大きなアイテム');

    expect(screen.queryByRole('button', {name: '分割する'})).not.toBeInTheDocument();
  });

  it('PO/SMでないユーザーが開いたとき、分割ボタンが表示されない', async () => {
    setAuthMock({employeeId: 'emp-3'});

    renderDetail();
    await screen.findByText('大きなアイテム');

    expect(screen.queryByRole('button', {name: '分割する'})).not.toBeInTheDocument();
  });

  it('分割ダイアログで子のStoryPoint合計が親と等しいとき、分割APIが呼ばれ成功メッセージが表示される', async () => {
    const user = userEvent.setup();
    (backlogItemService.splitBacklogItem as jest.Mock).mockResolvedValue({
      parent: {...mockItem13, status: 'DONE', statusLabel: '完了'},
      children: [
        {...mockItem13, id: 'item-101'},
        {...mockItem13, id: 'item-102'},
      ],
    });

    renderDetail();
    await user.click(await screen.findByRole('button', {name: '分割する'}));

    const spSelects = await screen.findAllByLabelText('StoryPoint');
    await user.click(spSelects[0]);
    await user.click(await screen.findByRole('option', {name: '5'}));
    await user.click(spSelects[1]);
    await user.click(await screen.findByRole('option', {name: '8'}));

    await user.click(screen.getByRole('button', {name: '分割を実行'}));

    await waitFor(() => {
      expect(backlogItemService.splitBacklogItem).toHaveBeenCalledWith('item-100', 'emp-1', [
        {title: '大きなアイテム', storyPoint: 5},
        {title: '大きなアイテム', storyPoint: 8},
      ]);
    });
    expect(await screen.findByText(/分割しました/)).toBeInTheDocument();
  });

  it('分割ダイアログで子のStoryPoint合計が親と等しくないとき、エラーが表示され分割APIが呼ばれない', async () => {
    const user = userEvent.setup();

    renderDetail();
    await user.click(await screen.findByRole('button', {name: '分割する'}));

    const spSelects = await screen.findAllByLabelText('StoryPoint');
    await user.click(spSelects[0]);
    await user.click(await screen.findByRole('option', {name: '5'}));
    await user.click(spSelects[1]);
    await user.click(await screen.findByRole('option', {name: '5'}));

    expect(await screen.findByText(/一致していません/)).toBeInTheDocument();
    expect(screen.getByRole('button', {name: '分割を実行'})).toBeDisabled();
    expect(backlogItemService.splitBacklogItem).not.toHaveBeenCalled();
  });

  it('分割数を変更したとき、子の入力行の数が変わる', async () => {
    const user = userEvent.setup();

    renderDetail();
    await user.click(await screen.findByRole('button', {name: '分割する'}));

    const countField = await screen.findByLabelText('分割数');
    await user.clear(countField);
    await user.type(countField, '3');

    expect(await screen.findByLabelText('タイトル 3')).toBeInTheDocument();
  });
});
