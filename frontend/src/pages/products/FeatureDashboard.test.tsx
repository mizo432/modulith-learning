import React from 'react';
import {fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import FeatureDashboard from './FeatureDashboard';
import featureDashboardService, {
  FeatureDashboard as DashboardData,
  FeatureDashboardEntry,
} from '../../services/featureDashboardService';

jest.mock('../../services/featureDashboardService');
jest.mock('react-router-dom', () => ({
  ...jest.requireActual('react-router-dom'),
  useParams: () => ({productId: 'prod-1', scrumTeamId: 'team-100'}),
  useNavigate: () => jest.fn(),
}));
jest.mock('../../contexts/AuthContext', () => ({
  useAuth: () => ({employeeId: 'emp-1'}),
}));

const mockService = featureDashboardService as jest.Mocked<typeof featureDashboardService>;

const entry = (overrides: Partial<FeatureDashboardEntry>): FeatureDashboardEntry => ({
  featureId: 'f-1',
  featureName: 'Feature 1',
  status: 'IN_PROGRESS',
  statusLabel: '進行中',
  storyTotalCount: 4,
  storyCompletedCount: 2,
  storyInProgressCount: 1,
  storyPendingCount: 1,
  valueRealizationStatus: '実現中',
  valueRealizationScore: null,
  releaseReadinessStatus: '依存関係の解決待ち',
  releaseReadinessScore: null,
  dependencyCount: 2,
  unresolvedDependencyCount: 1,
  updatedAt: '2026-12-02T22:00:00',
  ...overrides,
});

const dashboard = (features: FeatureDashboardEntry[]): DashboardData => ({
  scrumTeamId: 'team-100',
  totalFeatureCount: features.length,
  plannedFeatureCount: features.filter(f => f.status === 'PLANNED').length,
  inProgressFeatureCount: features.filter(f => f.status === 'IN_PROGRESS').length,
  doneFeatureCount: features.filter(f => f.status === 'DONE').length,
  features,
});

beforeEach(() => {
  jest.clearAllMocks();
});

test('概要パネルにFeature総数と状態別カウントが表示される', async () => {
  mockService.getDashboard.mockResolvedValue(
    dashboard([
      entry({featureId: 'f-1', featureName: 'Feature A', status: 'PLANNED', statusLabel: '計画済み'}),
      entry({featureId: 'f-2', featureName: 'Feature B'}),
      entry({featureId: 'f-3', featureName: 'Feature C', status: 'DONE', statusLabel: '完了'}),
    ]),
  );

  render(<FeatureDashboard/>);

  const summary = await screen.findByTestId('dashboard-summary');
  expect(within(summary).getByText('合計 3')).toBeInTheDocument();
  expect(within(summary).getByText('計画済み 1')).toBeInTheDocument();
  expect(within(summary).getByText('進行中 1')).toBeInTheDocument();
  expect(within(summary).getByText('完了 1')).toBeInTheDocument();
});

test('Featureカードに開発進捗・価値の実現状況・提供準備状況が区別して表示される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));

  render(<FeatureDashboard/>);

  expect(await screen.findByText('Feature 1')).toBeInTheDocument();
  expect(screen.getByText('開発進捗')).toBeInTheDocument();
  expect(screen.getByText('2/4 完了')).toBeInTheDocument();
  expect(screen.getByText('価値の実現状況')).toBeInTheDocument();
  expect(screen.getByText('実現中')).toBeInTheDocument();
  expect(screen.getByText('提供準備状況')).toBeInTheDocument();
  expect(screen.getByText('依存関係の解決待ち')).toBeInTheDocument();
  expect(screen.getByText('依存関係 2件（未解決 1件）')).toBeInTheDocument();
});

test('Featureカードを選択したとき、詳細パネルに内訳が表示される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));
  const user = userEvent.setup();

  render(<FeatureDashboard/>);

  await user.click(await screen.findByText('Feature 1'));

  const panel = await screen.findByTestId('feature-detail-panel');
  expect(within(panel).getByText('Feature 1 の詳細')).toBeInTheDocument();
  expect(within(panel).getByText('Story内訳')).toBeInTheDocument();
  expect(within(panel).getByText('総数 4件・完了 2件・進行中 1件・未着手 1件')).toBeInTheDocument();
});

test('Featureが0件のとき、Featureが登録されていない旨が表示される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([]));

  render(<FeatureDashboard/>);

  expect(await screen.findByText('Featureが登録されていません。')).toBeInTheDocument();
});

test('フィルタパネルに状態セレクトと期間入力とボタンが表示される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));

  render(<FeatureDashboard/>);

  expect(await screen.findByLabelText('状態')).toBeInTheDocument();
  expect(screen.getByLabelText('更新日（開始）')).toBeInTheDocument();
  expect(screen.getByLabelText('更新日（終了）')).toBeInTheDocument();
  expect(screen.getByRole('button', {name: '絞り込む'})).toBeInTheDocument();
  expect(screen.getByRole('button', {name: 'クリア'})).toBeInTheDocument();
});

test('状態を選んで絞り込むを押したとき、その状態で再取得される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));
  const user = userEvent.setup();

  render(<FeatureDashboard/>);
  await screen.findByText('Feature 1');

  fireEvent.mouseDown(await screen.findByLabelText('状態'));
  await user.click(await screen.findByRole('option', {name: '進行中'}));
  await user.click(screen.getByRole('button', {name: '絞り込む'}));

  await waitFor(() => {
    expect(mockService.getDashboard).toHaveBeenLastCalledWith('team-100', 'emp-1', {
      status: 'IN_PROGRESS',
    });
  });
});

test('期間を入力して絞り込むを押したとき、開始日と終了日が渡される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));
  const user = userEvent.setup();

  render(<FeatureDashboard/>);
  await screen.findByText('Feature 1');

  fireEvent.change(screen.getByLabelText('更新日（開始）'), {target: {value: '2026-11-01'}});
  fireEvent.change(screen.getByLabelText('更新日（終了）'), {target: {value: '2026-11-30'}});
  await user.click(screen.getByRole('button', {name: '絞り込む'}));

  await waitFor(() => {
    expect(mockService.getDashboard).toHaveBeenLastCalledWith('team-100', 'emp-1', {
      updatedFrom: '2026-11-01',
      updatedTo: '2026-11-30',
    });
  });
});

test('クリアを押したとき、フィルタなしで再取得され条件入力が初期化される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));
  const user = userEvent.setup();

  render(<FeatureDashboard/>);
  await screen.findByText('Feature 1');

  fireEvent.change(screen.getByLabelText('更新日（開始）'), {target: {value: '2026-11-01'}});
  await user.click(screen.getByRole('button', {name: '絞り込む'}));
  await waitFor(() => {
    expect(mockService.getDashboard).toHaveBeenLastCalledWith('team-100', 'emp-1', {
      updatedFrom: '2026-11-01',
    });
  });

  await user.click(screen.getByRole('button', {name: 'クリア'}));

  await waitFor(() => {
    expect(mockService.getDashboard).toHaveBeenLastCalledWith('team-100', 'emp-1', {});
  });
  expect((screen.getByLabelText('更新日（開始）') as HTMLInputElement).value).toBe('');
});

test('詳細パネルでレポート出力を押したとき、レポートがダウンロードされる', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));
  const downloadMock = jest.fn().mockResolvedValue(new Blob(['csv'], {type: 'text/csv'}));
  (mockService as unknown as Record<string, unknown>).downloadProgressReport = downloadMock;
  const createObjectURL = jest.fn(() => 'blob:mock-url');
  const revokeObjectURL = jest.fn();
  (URL as unknown as Record<string, unknown>).createObjectURL = createObjectURL;
  (URL as unknown as Record<string, unknown>).revokeObjectURL = revokeObjectURL;
  const clickSpy = jest
    .spyOn(HTMLAnchorElement.prototype, 'click')
    .mockImplementation(() => undefined);
  const user = userEvent.setup();

  render(<FeatureDashboard/>);
  await user.click(await screen.findByText('Feature 1'));
  const panel = await screen.findByTestId('feature-detail-panel');
  await user.click(within(panel).getByRole('button', {name: 'レポートを出力'}));

  await waitFor(() => {
    expect(downloadMock).toHaveBeenCalledWith('f-1', 'emp-1');
  });
  expect(createObjectURL).toHaveBeenCalled();
  expect(clickSpy).toHaveBeenCalled();
  clickSpy.mockRestore();
});

test('レポート出力が失敗したとき、エラーメッセージが表示される', async () => {
  mockService.getDashboard.mockResolvedValue(dashboard([entry({})]));
  const downloadMock = jest.fn().mockRejectedValue(new Error('failed'));
  (mockService as unknown as Record<string, unknown>).downloadProgressReport = downloadMock;
  const user = userEvent.setup();

  render(<FeatureDashboard/>);
  await user.click(await screen.findByText('Feature 1'));
  const panel = await screen.findByTestId('feature-detail-panel');
  await user.click(within(panel).getByRole('button', {name: 'レポートを出力'}));

  expect(await within(panel).findByText('レポートの出力に失敗しました。')).toBeInTheDocument();
});
