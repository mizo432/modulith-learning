import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import userEvent from '@testing-library/user-event';
import FeatureList from './FeatureList';
import featureService from '../../services/featureService';
import scrumTeamService from '../../services/scrumTeamService';

jest.mock('react-router-dom', () => ({
  ...jest.requireActual('react-router-dom'),
  useParams: () => ({
    productId: 'product-1',
    scrumTeamId: 'team-1',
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

jest.mock('../../services/scrumTeamService', () => ({
  __esModule: true,
  default: {
    getScrumTeamById: jest.fn(),
  },
}));

const mockTeam = {
  id: 'team-1',
  productId: 'product-1',
  name: 'テストチーム',
  poEmployeeId: 'emp-1',
  smEmployeeId: 'emp-2',
};

const mockFeature = {
  id: 'feature-1',
  name: 'フィーチャーA',
  description: '説明A',
  status: 'PLANNED',
  statusLabel: '計画中',
  scrumTeamId: 'team-1',
  createdAt: '2026-01-01T00:00:00Z',
};

const renderFeatureList = () => {
  return render(
    <MemoryRouter initialEntries={['/products/product-1/scrum-teams/team-1/features']}>
      <Routes>
        <Route
          path="/products/:productId/scrum-teams/:scrumTeamId/features"
          element={<FeatureList />}
        />
      </Routes>
    </MemoryRouter>,
  );
};

describe('FeatureList', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
    (featureService.getFeatures as jest.Mock).mockResolvedValue([mockFeature]);
  });

  it('フィーチャー一覧を取得したとき、名前とステータスが表示される', async () => {
    renderFeatureList();

    expect(await screen.findByText('フィーチャーA')).toBeInTheDocument();
    expect(screen.getByText('計画中')).toBeInTheDocument();
    expect(featureService.getFeatures).toHaveBeenCalledWith('team-1');
  });

  it('フィーチャーを作成したとき、作成APIが呼ばれ一覧に反映される', async () => {
    const user = userEvent.setup();
    (featureService.createFeature as jest.Mock).mockResolvedValue({
      ...mockFeature,
      id: 'feature-2',
      name: '新規フィーチャー',
    });
    (featureService.getFeatures as jest.Mock)
      .mockResolvedValueOnce([mockFeature])
      .mockResolvedValueOnce([mockFeature, {...mockFeature, id: 'feature-2', name: '新規フィーチャー'}]);

    renderFeatureList();
    await screen.findByText('フィーチャーA');

    await user.click(screen.getByRole('button', {name: 'フィーチャーを追加'}));
    await user.type(screen.getByLabelText(/名前/), '新規フィーチャー');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() => {
      expect(featureService.createFeature).toHaveBeenCalledWith({
        name: '新規フィーチャー',
        description: undefined,
        scrumTeamId: 'team-1',
        actorEmployeeId: 'emp-1',
      });
    });
    expect(await screen.findByText('新規フィーチャー')).toBeInTheDocument();
  });

  it('フィーチャーを削除したとき、確認後に削除APIが呼ばれる', async () => {
    const user = userEvent.setup();
    (featureService.deleteFeature as jest.Mock).mockResolvedValue(undefined);
    (featureService.getFeatures as jest.Mock)
      .mockResolvedValueOnce([mockFeature])
      .mockResolvedValueOnce([]);

    renderFeatureList();
    await screen.findByText('フィーチャーA');

    await user.click(screen.getByRole('button', {name: '削除'}));
    await user.click(await screen.findByRole('button', {name: '削除'}));

    await waitFor(() => {
      expect(featureService.deleteFeature).toHaveBeenCalledWith('feature-1', 'team-1', 'emp-1');
    });
  });
});
