import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import userEvent from '@testing-library/user-event';
import FeatureDetail from './FeatureDetail';
import featureService from '../../services/featureService';
import backlogItemService from '../../services/backlogItemService';

jest.mock('react-router-dom', () => ({
  ...jest.requireActual('react-router-dom'),
  useParams: () => ({
    productId: 'product-1',
    scrumTeamId: 'team-1',
    featureId: 'feature-1',
  }),
  useNavigate: () => jest.fn(),
}));

jest.mock('../../contexts/AuthContext', () => ({
  ...jest.requireActual('../../contexts/AuthContext'),
  useAuth: () => ({
    isAuthenticated: true,
    username: 'テストユーザー',
    isAdmin: false,
    isFirstLogin: false,
    employeeId: 'emp-1',
    login: jest.fn(),
    logout: jest.fn(),
    setFirstLogin: jest.fn(),
  }),
}));

jest.mock('../../services/featureService', () => ({
  __esModule: true,
  default: {
    getFeatures: jest.fn(),
    getFeature: jest.fn(),
    createFeature: jest.fn(),
    updateFeature: jest.fn(),
    deleteFeature: jest.fn(),
    assignBacklogItem: jest.fn(),
    removeBacklogItem: jest.fn(),
  },
}));

jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    getBacklogItemsByTeam: jest.fn(),
  },
}));

const mockFeature = {
  id: 'feature-1',
  name: 'フィーチャーA',
  description: '説明A',
  status: 'PLANNED',
  statusLabel: '計画中',
  scrumTeamId: 'team-1',
  createdAt: '2026-01-01T00:00:00Z',
  backlogItemIds: ['item-1'],
  completedStoryPoints: 3,
  totalStoryPoints: 6,
  progressPercentage: 50,
};

const mockAssignedItem = {
  id: 'item-1',
  scrumTeamId: 'team-1',
  title: '割当済みアイテム',
  status: 'ESTIMATED',
  statusLabel: '見積もり済み',
  creatorName: '作成者A',
  createdAt: '2026-01-01T00:00:00Z',
  storyPoint: 3,
};

const mockUnassignedItem = {
  id: 'item-2',
  scrumTeamId: 'team-1',
  title: '未割当アイテム',
  status: 'READY',
  statusLabel: '準備完了',
  creatorName: '作成者B',
  createdAt: '2026-01-02T00:00:00Z',
  storyPoint: 5,
};

const renderFeatureDetail = () => {
  return render(
    <MemoryRouter
      initialEntries={['/products/product-1/scrum-teams/team-1/features/feature-1']}
    >
      <Routes>
        <Route
          path="/products/:productId/scrum-teams/:scrumTeamId/features/:featureId"
          element={<FeatureDetail />}
        />
      </Routes>
    </MemoryRouter>,
  );
};

describe('FeatureDetail', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (featureService.getFeature as jest.Mock).mockResolvedValue(mockFeature);
    (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
      mockAssignedItem,
      mockUnassignedItem,
    ]);
  });

  it('詳細画面を開いたとき、進捗と割当済みバックログアイテムが表示される', async () => {
    renderFeatureDetail();

    expect(await screen.findByText('フィーチャーA')).toBeInTheDocument();
    expect(screen.getByText(/進捗 50%/)).toBeInTheDocument();
    expect(screen.getByText('割当済みアイテム')).toBeInTheDocument();
  });

  it('割当モーダルでアイテムを選んで保存したとき、割当APIが呼ばれる', async () => {
    const user = userEvent.setup();
    (featureService.assignBacklogItem as jest.Mock).mockResolvedValue(undefined);

    renderFeatureDetail();
    await screen.findByText('フィーチャーA');

    await user.click(screen.getByRole('button', {name: 'アイテムを割り当て'}));
    await user.click(await screen.findByLabelText(/未割当アイテム/));
    await user.click(screen.getByRole('button', {name: '割り当て'}));

    await waitFor(() => {
      expect(featureService.assignBacklogItem).toHaveBeenCalledWith(
        'feature-1',
        'item-2',
        'team-1',
        'emp-1',
      );
    });
  });

  it('割当済みアイテムを解除したとき、解除APIが呼ばれる', async () => {
    const user = userEvent.setup();
    (featureService.removeBacklogItem as jest.Mock).mockResolvedValue(undefined);

    renderFeatureDetail();
    await screen.findByText('割当済みアイテム');

    await user.click(screen.getByRole('button', {name: '解除'}));

    await waitFor(() => {
      expect(featureService.removeBacklogItem).toHaveBeenCalledWith(
        'feature-1',
        'item-1',
        'team-1',
        'emp-1',
      );
    });
  });

  it('ステータスを変更したとき、更新APIが新しいステータスで呼ばれる', async () => {
    const user = userEvent.setup();
    (featureService.updateFeature as jest.Mock).mockResolvedValue({
      ...mockFeature,
      status: 'IN_PROGRESS',
      statusLabel: '進行中',
    });

    renderFeatureDetail();
    await screen.findByText('フィーチャーA');

    await user.click(screen.getByLabelText('ステータスを変更'));
    await user.click(await screen.findByRole('option', {name: '進行中'}));

    await waitFor(() => {
      expect(featureService.updateFeature).toHaveBeenCalledWith('feature-1', {
        name: 'フィーチャーA',
        description: '説明A',
        status: 'IN_PROGRESS',
        scrumTeamId: 'team-1',
        actorEmployeeId: 'emp-1',
      });
    });
  });
});
