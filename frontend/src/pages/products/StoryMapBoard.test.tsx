import React from 'react';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import userEvent from '@testing-library/user-event';
import StoryMapBoard from './StoryMapBoard';
import storyMapService from '../../services/storyMapService';
import scrumTeamService from '../../services/scrumTeamService';
import backlogItemService from '../../services/backlogItemService';
import personaService from '../../services/personaService';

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

jest.mock('../../services/storyMapService', () => ({
  __esModule: true,
  default: {
    listStoryMaps: jest.fn(),
    getStoryMapTree: jest.fn(),
    getChangeHistories: jest.fn(),
    publishStoryMap: jest.fn(),
    createStoryMapVersion: jest.fn(),
    getStoryMapVersions: jest.fn(),
    createStoryMap: jest.fn(),
    updateStoryMap: jest.fn(),
    deleteStoryMap: jest.fn(),
    addActivity: jest.fn(),
    updateActivity: jest.fn(),
    deleteActivity: jest.fn(),
    reorderActivities: jest.fn(),
    addTask: jest.fn(),
    updateTask: jest.fn(),
    deleteTask: jest.fn(),
    reorderTasks: jest.fn(),
    placeStory: jest.fn(),
    moveStory: jest.fn(),
    removeStory: jest.fn(),
    reorderStories: jest.fn(),
    setPersona: jest.fn(),
    removePersona: jest.fn(),
    addReleaseSlice: jest.fn(),
    updateReleaseSlice: jest.fn(),
    deleteReleaseSlice: jest.fn(),
    reorderReleaseSlices: jest.fn(),
    assignStoryToSlice: jest.fn(),
    moveAssignment: jest.fn(),
    removeAssignment: jest.fn(),
  },
}));

jest.mock('../../services/scrumTeamService', () => ({
  __esModule: true,
  default: {
    getScrumTeamById: jest.fn(),
  },
}));

jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    getBacklogItemsByTeam: jest.fn(),
  },
}));

jest.mock('../../services/personaService', () => ({
  __esModule: true,
  default: {
    getPersonas: jest.fn(),
    getPersona: jest.fn(),
    createPersona: jest.fn(),
  },
}));

const mockTeam = {
  id: 'team-1',
  productId: 'product-1',
  name: 'テストチーム',
  poEmployeeId: 'emp-1',
  smEmployeeId: 'emp-2',
  memberEmployeeIds: ['emp-1', 'emp-2', 'emp-3'],
  businessDomain: 'テスト',
  createdAt: '2026-01-01T00:00:00',
  updatedAt: '2026-01-01T00:00:00',
};

const mockMap = {
  id: 'map-1',
  scrumTeamId: 'team-1',
  productId: 'product-1',
  mapName: '購入体験マップ',
  description: null,
  status: 'DRAFT' as const,
  statusLabel: '下書き',
  creatorEmployeeId: 'emp-1',
  createdAt: '2026-01-01T00:00:00',
  updatedAt: '2026-01-01T00:00:00',
};

const mockTree = {
  ...mockMap,
  personaIds: [] as string[],
  activities: [
    {
      id: 'activity-1',
      name: '探す',
      description: null,
      personaId: null,
      displayOrder: 0,
      tasks: [
        {
          id: 'task-1',
          name: '商品を探す',
          description: null,
          expectedOutcome: null,
          painPoint: null,
          opportunity: null,
          displayOrder: 0,
          stories: [
            {
              placementId: 'placement-1',
              backlogItemId: 'item-1',
              title: '検索フォームを表示する',
              storyPoint: 3,
              status: 'SUGGESTED',
              statusLabel: '提案済み',
              displayOrder: 0,
            },
          ],
        },
      ],
    },
    {
      id: 'activity-2',
      name: '買う',
      description: null,
      personaId: null,
      displayOrder: 1,
      tasks: [],
    },
  ],
};

const mockItems = [
  {
    id: 'item-1',
    scrumTeamId: 'team-1',
    title: '検索フォームを表示する',
    status: 'SUGGESTED',
    statusLabel: '提案済み',
    creatorName: 'PO',
    createdAt: '2026-01-01T00:00:00',
  },
  {
    id: 'item-2',
    scrumTeamId: 'team-1',
    title: '決済する',
    status: 'SUGGESTED',
    statusLabel: '提案済み',
    creatorName: 'PO',
    createdAt: '2026-01-01T00:00:00',
  },
];

const mockPersonas = [
  {
    id: 101,
    name: '初心者ユーザー',
    userProfile: '初めて購入する人',
    createdAt: '2026-01-01T00:00:00',
    updatedAt: '2026-01-01T00:00:00',
  },
  {
    id: 102,
    name: '熟練ユーザー',
    userProfile: '何度も購入している人',
    createdAt: '2026-01-01T00:00:00',
    updatedAt: '2026-01-01T00:00:00',
  },
];

const mockTreeWithSlices = {
  ...mockTree,
  releaseSlices: [
    {
      id: 'slice-1',
      name: 'MVP',
      description: '最初に出す範囲',
      displayOrder: 0,
      storyCount: 1,
      totalStoryPoints: 3,
      stories: [
        {
          assignmentId: 'assignment-1',
          backlogItemId: 'item-1',
          title: '検索フォームを表示する',
          storyPoint: 3,
          status: 'SUGGESTED',
          statusLabel: '提案済み',
        },
      ],
    },
    {
      id: 'slice-2',
      name: '第2リリース',
      description: null,
      displayOrder: 1,
      storyCount: 0,
      totalStoryPoints: 0,
      stories: [],
    },
  ],
};

const mockTreeWithPersona = {
  ...mockTree,
  personaIds: ['101'],
  activities: [{...mockTree.activities[0], personaId: '101'}, mockTree.activities[1]],
};

const mockHistories = [
  {
    id: 'history-1',
    changeType: 'CREATE',
    changeTypeLabel: '作成',
    targetEntity: 'ACTIVITY',
    targetEntityLabel: 'Activity',
    targetId: 'activity-1',
    changeContent: 'Activity「探す」を作成',
    changedById: '101',
    changedAt: '2026-12-04T10:00:00',
  },
];

const renderBoard = () =>
  render(
    <MemoryRouter initialEntries={['/products/product-1/scrum-teams/team-1/story-maps']}>
      <Routes>
        <Route
          path="/products/:productId/scrum-teams/:scrumTeamId/story-maps"
          element={<StoryMapBoard />}
        />
      </Routes>
    </MemoryRouter>,
  );

describe('StoryMapBoard（UC-BL-023 第1段）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
    (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue(mockItems);
    (storyMapService.listStoryMaps as jest.Mock).mockResolvedValue([mockMap]);
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(mockTree);
    (storyMapService.getStoryMapVersions as jest.Mock).mockResolvedValue([]);
    (personaService.getPersonas as jest.Mock).mockResolvedValue(mockPersonas);
  });

  it('ツリーが表示されたとき、Activity・Task・Storyカードが順序どおりに表示されること', async () => {
    renderBoard();

    expect(await screen.findByText('探す')).toBeInTheDocument();
    expect(screen.getByText('買う')).toBeInTheDocument();
    expect(screen.getByText('商品を探す')).toBeInTheDocument();
    expect(screen.getByText('検索フォームを表示する')).toBeInTheDocument();
    expect(screen.getByText('SP 3')).toBeInTheDocument();
    expect(storyMapService.getStoryMapTree).toHaveBeenCalledWith('map-1', 'emp-1');
  });

  it('マップを作成したとき、作成APIが呼ばれツリーが再読み込みされること', async () => {
    const user = userEvent.setup();
    (storyMapService.createStoryMap as jest.Mock).mockResolvedValue({...mockMap, id: 'map-2', mapName: '新しいマップ'});
    (storyMapService.listStoryMaps as jest.Mock).mockResolvedValue([mockMap, {...mockMap, id: 'map-2', mapName: '新しいマップ'}]);
    renderBoard();
    await screen.findByText('探す');

    await user.click(screen.getByRole('button', {name: 'マップを作成'}));
    await user.type(screen.getByLabelText('マップ名'), '新しいマップ');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() =>
      expect(storyMapService.createStoryMap).toHaveBeenCalledWith(
        expect.objectContaining({mapName: '新しいマップ', scrumTeamId: 'team-1', productId: 'product-1', actorEmployeeId: 'emp-1'}),
      ),
    );
    await waitFor(() => expect(storyMapService.getStoryMapTree).toHaveBeenCalledWith('map-2', 'emp-1'));
  });

  it('Activityを追加したとき、追加APIが呼ばれツリーが再読み込みされること', async () => {
    const user = userEvent.setup();
    (storyMapService.addActivity as jest.Mock).mockResolvedValue({id: 'activity-3'});
    renderBoard();
    await screen.findByText('探す');
    const callsBefore = (storyMapService.getStoryMapTree as jest.Mock).mock.calls.length;

    await user.click(screen.getByRole('button', {name: 'Activityを追加'}));
    await user.type(screen.getByLabelText('Activity名'), '届ける');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() =>
      expect(storyMapService.addActivity).toHaveBeenCalledWith(
        'map-1',
        expect.objectContaining({name: '届ける', actorEmployeeId: 'emp-1'}),
      ),
    );
    await waitFor(() =>
      expect((storyMapService.getStoryMapTree as jest.Mock).mock.calls.length).toBeGreaterThan(callsBefore),
    );
  });

  it('既存項目をTaskに配置したとき、配置APIが呼ばれツリーが再読み込みされること', async () => {
    const user = userEvent.setup();
    (storyMapService.placeStory as jest.Mock).mockResolvedValue(mockTree);
    renderBoard();
    await screen.findByText('探す');

    await user.click(screen.getByRole('button', {name: 'Storyを配置'}));
    fireEvent.mouseDown(screen.getByLabelText('バックログ項目'));
    await user.click(await screen.findByRole('option', {name: '決済する'}));
    await user.click(screen.getByRole('button', {name: '配置する'}));

    await waitFor(() =>
      expect(storyMapService.placeStory).toHaveBeenCalledWith('task-1', 'item-2', 'emp-1'),
    );
  });

  it('編集できない（メンバーでない）とき、追加・編集ボタンが表示されないこと', async () => {
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue({
      ...mockTeam,
      poEmployeeId: 'emp-9',
      smEmployeeId: 'emp-8',
      memberEmployeeIds: ['emp-9', 'emp-8'],
    });
    renderBoard();

    expect(await screen.findByText('探す')).toBeInTheDocument();
    expect(screen.queryByRole('button', {name: 'マップを作成'})).not.toBeInTheDocument();
    expect(screen.queryByRole('button', {name: 'Activityを追加'})).not.toBeInTheDocument();
    expect(screen.queryByRole('button', {name: 'Storyを配置'})).not.toBeInTheDocument();
  });
});

describe('StoryMapBoard Persona設定（UC-BL-023 Persona設定）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
    (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue(mockItems);
    (storyMapService.listStoryMaps as jest.Mock).mockResolvedValue([mockMap]);
    (personaService.getPersonas as jest.Mock).mockResolvedValue(mockPersonas);
  });

  it('ツリーにPersonaが設定されているとき、Persona名のチップとActivityのPersonaチップが表示されること', async () => {
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(mockTreeWithPersona);
    renderBoard();

    expect(await screen.findByText('初心者ユーザー')).toBeInTheDocument();
    expect(screen.getByText('Persona: 初心者ユーザー')).toBeInTheDocument();
  });

  it('Personaを設定したとき、設定APIが呼ばれ更新後のツリーが表示されること', async () => {
    const user = userEvent.setup();
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(mockTree);
    (storyMapService.setPersona as jest.Mock).mockResolvedValue({...mockTree, personaIds: ['102']});
    renderBoard();
    await screen.findByText('探す');

    fireEvent.mouseDown(screen.getByLabelText('追加するPersona'));
    await user.click(await screen.findByRole('option', {name: '熟練ユーザー'}));
    await user.click(screen.getByRole('button', {name: 'Personaを設定'}));

    await waitFor(() =>
      expect(storyMapService.setPersona).toHaveBeenCalledWith('map-1', '102', 'emp-1'),
    );
    expect(await screen.findByText('熟練ユーザー')).toBeInTheDocument();
  });

  it('Personaチップを削除したとき、解除APIが呼ばれること', async () => {
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(mockTreeWithPersona);
    (storyMapService.removePersona as jest.Mock).mockResolvedValue(mockTree);
    renderBoard();

    const chipLabel = await screen.findByText('初心者ユーザー');
    const chip = chipLabel.closest('.MuiChip-root');
    const deleteIcon = chip?.querySelector('.MuiChip-deleteIcon');
    expect(deleteIcon).not.toBeNull();
    fireEvent.click(deleteIcon as Element);

    await waitFor(() =>
      expect(storyMapService.removePersona).toHaveBeenCalledWith('map-1', '101', 'emp-1'),
    );
  });

  it('Activity追加ダイアログでPersonaを選んだとき、追加APIにpersonaIdが含まれること', async () => {
    const user = userEvent.setup();
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(mockTree);
    (storyMapService.addActivity as jest.Mock).mockResolvedValue({id: 'activity-3'});
    renderBoard();
    await screen.findByText('探す');

    await user.click(screen.getByRole('button', {name: 'Activityを追加'}));
    await user.type(screen.getByLabelText('Activity名'), '届ける');
    fireEvent.mouseDown(screen.getByLabelText('Persona'));
    await user.click(await screen.findByRole('option', {name: '初心者ユーザー'}));
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() =>
      expect(storyMapService.addActivity).toHaveBeenCalledWith(
        'map-1',
        expect.objectContaining({name: '届ける', personaId: '101', actorEmployeeId: 'emp-1'}),
      ),
    );
  });
});

describe('StoryMapBoard Release Slice（UC-BL-023 第2段）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
    (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue(mockItems);
    (storyMapService.listStoryMaps as jest.Mock).mockResolvedValue([mockMap]);
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(mockTreeWithSlices);
    (personaService.getPersonas as jest.Mock).mockResolvedValue(mockPersonas);
  });

  it('Sliceが表示されたとき、名称・Story数・ポイント合計が表示されること', async () => {
    renderBoard();

    expect(await screen.findByRole('heading', {name: 'MVP'})).toBeInTheDocument();
    expect(screen.getByText('Story 1件')).toBeInTheDocument();
    expect(screen.getByText('合計 3 pt')).toBeInTheDocument();
    expect(screen.getByText('第2リリース')).toBeInTheDocument();
    expect(screen.getByText('Story 0件')).toBeInTheDocument();
    expect(screen.getAllByText('検索フォームを表示する')).toHaveLength(2);
  });

  it('Sliceを追加したとき、追加APIが呼ばれること', async () => {
    const user = userEvent.setup();
    (storyMapService.addReleaseSlice as jest.Mock).mockResolvedValue({id: 'slice-3'});
    renderBoard();
    await screen.findByText('Story 1件');

    await user.click(screen.getByRole('button', {name: 'Sliceを追加'}));
    await user.type(screen.getByLabelText('Slice名'), '第3リリース');
    await user.click(screen.getByRole('button', {name: '保存'}));

    await waitFor(() =>
      expect(storyMapService.addReleaseSlice).toHaveBeenCalledWith(
        'map-1',
        expect.objectContaining({name: '第3リリース', actorEmployeeId: 'emp-1'}),
      ),
    );
  });

  it('配置済みStoryをSliceへ割り当てたとき、割り当てAPIが呼ばれること', async () => {
    const user = userEvent.setup();
    (storyMapService.assignStoryToSlice as jest.Mock).mockResolvedValue(mockTreeWithSlices);
    renderBoard();
    await screen.findByText('Story 1件');

    const selects = screen.getAllByLabelText('割り当てるStory');
    fireEvent.mouseDown(selects[1]);
    await user.click(await screen.findByRole('option', {name: '検索フォームを表示する'}));
    const assignButtons = screen.getAllByRole('button', {name: '割り当て'});
    await user.click(assignButtons[1]);

    await waitFor(() =>
      expect(storyMapService.assignStoryToSlice).toHaveBeenCalledWith('slice-2', 'item-1', 'emp-1'),
    );
  });

  it('割り当てを解除したとき、解除APIが呼ばれること', async () => {
    const user = userEvent.setup();
    (storyMapService.removeAssignment as jest.Mock).mockResolvedValue(undefined);
    renderBoard();
    await screen.findByText('Story 1件');

    await user.click(screen.getByRole('button', {name: '割り当てを解除'}));

    await waitFor(() =>
      expect(storyMapService.removeAssignment).toHaveBeenCalledWith('assignment-1', 'emp-1'),
    );
  });
});

describe('StoryMapBoard 変更履歴（UC-BL-023 第3段）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
    (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue(mockItems);
    (storyMapService.listStoryMaps as jest.Mock).mockResolvedValue([mockMap]);
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(mockTree);
    (personaService.getPersonas as jest.Mock).mockResolvedValue(mockPersonas);
    (storyMapService.getChangeHistories as jest.Mock).mockResolvedValue(mockHistories);
  });

  it('変更履歴ボタンから履歴ダイアログが表示されること', async () => {
    const user = userEvent.setup();
    renderBoard();

    expect(await screen.findByText('探す')).toBeInTheDocument();
    await user.click(screen.getByRole('button', {name: '変更履歴'}));

    expect(await screen.findByText('Activity「探す」を作成')).toBeInTheDocument();
    expect(storyMapService.getChangeHistories).toHaveBeenCalledWith('map-1', 'emp-1');
  });

  it('POが公開ボタンを押したとき、公開APIが呼ばれること', async () => {
    const user = userEvent.setup();
    (storyMapService.publishStoryMap as jest.Mock).mockResolvedValue({
      ...mockMap,
      status: 'PUBLISHED',
      statusLabel: '公開',
      mapVersion: '1',
    });
    renderBoard();
    await screen.findByText('探す');

    await user.click(screen.getByRole('button', {name: '公開'}));

    await waitFor(() =>
      expect(storyMapService.publishStoryMap).toHaveBeenCalledWith('map-1', 'emp-1'),
    );
  });

  it('公開済みマップでは編集ボタンが表示されず、新しいバージョンを作成できること', async () => {
    const user = userEvent.setup();
    const publishedMap = {
      ...mockMap,
      status: 'PUBLISHED' as const,
      statusLabel: '公開',
      mapVersion: '1',
    };
    const publishedTree = {...mockTree, status: 'PUBLISHED' as const, statusLabel: '公開', mapVersion: '1'};
    (storyMapService.listStoryMaps as jest.Mock).mockResolvedValue([publishedMap]);
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(publishedTree);
    (storyMapService.getStoryMapVersions as jest.Mock).mockResolvedValue([
      publishedMap,
      {...mockMap, id: 'map-2', status: 'DRAFT' as const, statusLabel: '下書き', mapVersion: '2'},
    ]);
    (storyMapService.createStoryMapVersion as jest.Mock).mockResolvedValue({
      ...mockMap,
      id: 'map-2',
      mapVersion: '2',
    });
    renderBoard();
    await screen.findByText('探す');

    expect(screen.queryByRole('button', {name: 'Activityを追加'})).not.toBeInTheDocument();
    expect(screen.queryByRole('button', {name: 'マップを編集'})).not.toBeInTheDocument();
    expect(screen.getByText('バージョン 1')).toBeInTheDocument();

    await user.click(screen.getByRole('button', {name: '新しいバージョンを作成'}));

    await waitFor(() =>
      expect(storyMapService.createStoryMapVersion).toHaveBeenCalledWith('map-1', 'emp-1'),
    );
  });

  it('バージョン一覧から別のバージョンへ切り替えられること', async () => {
    const user = userEvent.setup();
    const publishedMap = {
      ...mockMap,
      status: 'PUBLISHED' as const,
      statusLabel: '公開',
      mapVersion: '1',
    };
    const publishedTree = {...mockTree, status: 'PUBLISHED' as const, statusLabel: '公開', mapVersion: '1'};
    (storyMapService.listStoryMaps as jest.Mock).mockResolvedValue([publishedMap]);
    (storyMapService.getStoryMapTree as jest.Mock).mockResolvedValue(publishedTree);
    (storyMapService.getStoryMapVersions as jest.Mock).mockResolvedValue([
      publishedMap,
      {...mockMap, id: 'map-2', status: 'DRAFT' as const, statusLabel: '下書き', mapVersion: '2'},
    ]);
    renderBoard();
    await screen.findByText('探す');

    await user.click(screen.getByRole('combobox', {name: 'バージョン'}));
    await user.click(await screen.findByRole('option', {name: 'バージョン 2（下書き）'}));

    await waitFor(() =>
      expect(storyMapService.getStoryMapTree).toHaveBeenCalledWith('map-2', 'emp-1'),
    );
  });
});
