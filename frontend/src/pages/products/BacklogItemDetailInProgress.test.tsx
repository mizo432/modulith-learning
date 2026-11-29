import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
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
    IN_PROGRESS: 'IN_PROGRESS',
    DONE: 'DONE',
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

function mockItem(overrides = {}) {
  return {
    id: 'item-100',
    scrumTeamId: 'team-1',
    title: 'テストアイテム',
    description: 'テスト説明',
    status: 'ESTIMATED',
    statusLabel: '見積もり済み',
    priority: 1,
    creatorName: 'テストユーザー',
    storyPoint: 13,
    sprintId: 'sprint-1',
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T01:00:00Z',
    ...overrides,
  };
}

function setup(item: any) {
  mockUseAuth.mockReturnValue({
    isAuthenticated: true,
    username: 'テストユーザー',
    isAdmin: false,
    isFirstLogin: false,
    employeeId: 'emp-1',
    login: jest.fn(),
    logout: jest.fn(),
    setFirstLogin: jest.fn(),
  });
  (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
  (backlogItemService.getBacklogItem as jest.Mock).mockResolvedValue(item);
  (backlogItemService.getComments as jest.Mock).mockResolvedValue([]);
  (backlogItemService.getAttachments as jest.Mock).mockResolvedValue([]);
  (backlogItemService.getDependencies as jest.Mock).mockResolvedValue({backlogItemId: 'item-100', dependencies: [], dependents: []});
  (backlogItemService.getAssignableSprints as jest.Mock).mockResolvedValue([]);
  (backlogItemService.changeStatus as jest.Mock).mockResolvedValue(item);
  (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([]);
  render(
    <MemoryRouter>
      <BacklogItemDetail />
    </MemoryRouter>,
  );
}

describe('UC-BL-032 開始・完了ボタン', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  test('ESTIMATEDでスプリント割当済みのとき開始ボタンが表示され、クリックでIN_PROGRESSへ遷移すること', async () => {
    setup(mockItem());
    const startButton = await screen.findByRole('button', {name: '開始'});
    await userEvent.click(startButton);
    await waitFor(() => {
      expect(backlogItemService.changeStatus).toHaveBeenCalledWith('item-100', 'IN_PROGRESS', 'emp-1');
    });
  });

  test('ESTIMATEDでスプリント未割当のとき開始ボタンが表示されないこと', async () => {
    setup(mockItem({sprintId: undefined}));
    await screen.findByText('テストアイテム');
    expect(screen.queryByRole('button', {name: '開始'})).not.toBeInTheDocument();
  });

  test('IN_PROGRESSのとき完了ボタンが表示され、クリックでDONEへ遷移すること', async () => {
    setup(mockItem({status: 'IN_PROGRESS', statusLabel: '進行中'}));
    const completeButton = await screen.findByRole('button', {name: '完了'});
    await userEvent.click(completeButton);
    await waitFor(() => {
      expect(backlogItemService.changeStatus).toHaveBeenCalledWith('item-100', 'DONE', 'emp-1');
    });
  });

  test('IN_PROGRESSのとき状態ラベルが進行中と表示されること', async () => {
    setup(mockItem({status: 'IN_PROGRESS', statusLabel: '進行中'}));
    expect(await screen.findByText('進行中')).toBeInTheDocument();
  });

  test('DONEのとき状態ラベルが完了と表示され、開始・完了ボタンが表示されないこと', async () => {
    setup(mockItem({status: 'DONE', statusLabel: '完了'}));
    expect(await screen.findByText('完了')).toBeInTheDocument();
    expect(screen.queryByRole('button', {name: '開始'})).not.toBeInTheDocument();
    expect(screen.queryByRole('button', {name: '完了'})).not.toBeInTheDocument();
  });
});
