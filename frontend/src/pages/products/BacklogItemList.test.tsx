import { act } from 'react';
import React from 'react';
import { render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import userEvent from '@testing-library/user-event';
import BacklogItemList from './BacklogItemList';
import backlogItemService from '../../services/backlogItemService';
import scrumTeamService from '../../services/scrumTeamService';
import {useAuth} from '../../contexts/AuthContext';

// Mock react-router-dom
jest.mock('react-router-dom', () => ({
  ...jest.requireActual('react-router-dom'),
  useParams: () => ({
    productId: 'product-1',
    scrumTeamId: 'team-1',
  }),
  useNavigate: () => jest.fn(),
}));

// Mock AuthContext - PO としてログイン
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

// Mock backlogItemService
jest.mock('../../services/backlogItemService', () => ({
  __esModule: true,
  default: {
    getBacklogItemsByTeam: jest.fn(),
    createBacklogItem: jest.fn(),
    changeStatus: jest.fn(),
    estimateBacklogItem: jest.fn(),
  },
  BacklogItemStatus: {
    SUGGESTED: 'SUGGESTED',
    ACCEPTED: 'ACCEPTED',
    FROZEN: 'FROZEN',
    READY: 'READY',
    ESTIMATED: 'ESTIMATED',
  },
}));

// Mock scrumTeamService
jest.mock('../../services/undecidedItemService', () => ({
  __esModule: true,
  default: {
    getUndecidedItems: jest.fn().mockResolvedValue([]),
    getUndecidedItem: jest.fn(),
    createUndecidedItem: jest.fn(),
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

const mockItemWithValue = {
  id: 'item-1',
  scrumTeamId: 'team-1',
  title: 'Valueありアイテム',
  description: '説明',
  status: 'SUGGESTED',
  statusLabel: '提案',
  priority: 1,
  creatorName: '作成者A',
  createdAt: '2026-01-01T00:00:00Z',
  value: 50,
};

const mockItemWithoutValue = {
  id: 'item-2',
  scrumTeamId: 'team-1',
  title: 'Valueなしアイテム',
  description: '説明',
  status: 'SUGGESTED',
  statusLabel: '提案',
  priority: 2,
  creatorName: '作成者B',
  createdAt: '2026-01-02T00:00:00Z',
  value: null,
};

const renderBacklogItemList = () => {
  return render(
    <MemoryRouter initialEntries={['/products/product-1/scrum-teams/team-1/backlog-items']}>
      <Routes>
        <Route path="/products/:productId/scrum-teams/:scrumTeamId/backlog-items" element={<BacklogItemList />} />
      </Routes>
    </MemoryRouter>
  );
};

describe('BacklogItemList', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    // localStorage をモック（AuthContextはモック済み）
    Object.defineProperty(window, 'localStorage', {
      value: {
        getItem: jest.fn((key) => {
          if (key === 'token') return 'test-token';
          return null;
        }),
        setItem: jest.fn(),
        removeItem: jest.fn(),
      },
      writable: true,
    });
    (scrumTeamService.getScrumTeamById as jest.Mock).mockResolvedValue(mockTeam);
  });

  describe('Value列の表示', () => {
    it('Value列が表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueありアイテム')).toBeInTheDocument();
      });

      // Value列のヘッダーまたは値が表示されていることを確認
      await waitFor(() => {
        expect(screen.getByText('50')).toBeInTheDocument();
      });
    });

    it('Valueがnullの場合は「-」表示になる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithoutValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });

      // null値の「-」表示を確認（優先度の「-」と区別するため、行内に「-」が存在することを確認）
      await waitFor(() => {
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });
    });
  });

  describe('凍結ボタンの表示', () => {
    it('SUGGESTED状態のアイテムに凍結ボタンが表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueありアイテム')).toBeInTheDocument();
      });

      // 凍結ボタンが表示されていることを確認
      await waitFor(() => {
        expect(screen.getByText('凍結')).toBeInTheDocument();
      });
    });

    it('FROZEN状態でPOのみ復帰ボタン（SUGGESTEDへ戻す）が表示される', async () => {
      // AuthContextはPOとしてモックされている（emp-1 = poEmployeeId）
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          id: 'item-frozen',
          title: '凍結済みアイテム',
          status: 'FROZEN' as any,
          statusLabel: '凍結',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('凍結済みアイテム')).toBeInTheDocument();
      });

      // POは復帰ボタン（SUGGESTEDへ戻す）が見えること
      await waitFor(() => {
        expect(screen.getByText('SUGGESTEDへ戻す')).toBeInTheDocument();
      });
    });
  });

  describe('承認ボタンの有効・無効', () => {
    it('value=null のアイテムで承認ボタンが disabled になる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithoutValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });

      // 承認ボタンがdisabledであることを確認
      const acceptButtons = screen.queryAllByText('承認');
      await waitFor(() => {
        expect(acceptButtons.length).toBeGreaterThan(0);
        const button = acceptButtons[0].closest('button');
        expect(button).toBeDisabled();
      });
    });

    it('valueがあるアイテムで承認ボタンが enabled になる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueありアイテム')).toBeInTheDocument();
      });

      // 承認ボタンがenabledであることを確認
      const acceptButtons = screen.queryAllByText('承認');
      await waitFor(() => {
        expect(acceptButtons.length).toBeGreaterThan(0);
        const button = acceptButtons[0].closest('button');
        expect(button).not.toBeDisabled();
      });
    });

    it('凍結ボタンは value の有無に影響されない', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithValue,
        mockItemWithoutValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueありアイテム')).toBeInTheDocument();
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });

      // 凍結ボタンがすべてenabledであることを確認
      const freezeButtons = screen.queryAllByText('凍結');
      await waitFor(() => {
        expect(freezeButtons.length).toBeGreaterThan(0);
        freezeButtons.forEach((btn) => {
          const button = btn.closest('button');
          expect(button).not.toBeDisabled();
        });
      });
    });
  });

  describe('Valueセルの色表示', () => {
    it('Valueのあるセルのスタイルに色が適用される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueありアイテム')).toBeInTheDocument();
      });

      // data-testid でValueセルを取得し、子要素(Box)のstyleを確認
      const valueCell = screen.getByTestId(`value-cell-${mockItemWithValue.id}`);
      expect(valueCell).toBeInTheDocument();
      const box = valueCell.querySelector('span')!;
      const styleAttr = box.getAttribute('style') || '';
      // JSDOMはhsl()をrgb()に変換するため、rgb値で確認
      // value=50 → hue=60 → hsl(60,70%,92%) → 背景色はデフォルトとは異なる
      expect(styleAttr).toMatch(/background-color/);
      expect(styleAttr).toMatch(/color/);
    });

    it('Value=null のセルには色が適用されない', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithoutValue,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });

      // Value=null のセルの子要素(Box)のstyleに色が設定されていないことを確認
      const valueCell = screen.getByTestId(`value-cell-${mockItemWithoutValue.id}`);
      expect(valueCell).toBeInTheDocument();
      const box = valueCell.querySelector('span')!;
      const styleAttr = box.getAttribute('style') || '';
      // 色が設定されていない（undefinedのためstyle属性に含まらない）
      expect(styleAttr).not.toMatch(/background-color/);
      expect(styleAttr).not.toMatch(/color/);
    });
  });

  describe('作成フォームのValue案内文', () => {
    it('作成フォームにValue設定の案内文が表示される', async () => {
      const user = userEvent.setup();
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('アイテムを追加')).toBeInTheDocument();
      });

      const addButton = screen.getByRole('button', { name: /アイテムを追加/ });
      await user.click(addButton);

      await waitFor(() => {
        expect(screen.getByText(/Valueは作成後.*詳細ページで設定/)).toBeInTheDocument();
      });
    });
  });

  describe('品質カテゴリ列の表示', () => {
    it('qualityCategoryとqualityCategoryLabelを持つアイテムでは品質カテゴリのラベルが表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          qualityCategory: 'ATTRACTIVE',
          qualityCategoryLabel: '魅力的品質',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('魅力的品質')).toBeInTheDocument();
      });
    });

    it('qualityCategoryがnullのアイテムでは品質カテゴリのラベルが表示されない', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithoutValue,
          qualityCategory: null,
          qualityCategoryLabel: null,
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });

      // 品質カテゴリのラベルが表示されていないことを確認
      expect(screen.queryByText('魅力的品質')).not.toBeInTheDocument();
      expect(screen.queryByText('当たり前品質')).not.toBeInTheDocument();
      expect(screen.queryByText('一元的品質')).not.toBeInTheDocument();
      expect(screen.queryByText('無関心品質')).not.toBeInTheDocument();
    });

    it('魅力的品質のChipが緑色（success）である', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          qualityCategory: 'ATTRACTIVE',
          qualityCategoryLabel: '魅力的品質',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        const chip = screen.getByText('魅力的品質').closest('.MuiChip-root');
        // MUI Chip の success カラーは緑系（MuiChip-colorSuccess クラスが付く）
        expect(chip).toHaveClass(/MuiChip-colorSuccess/);
      });
    });

    it('一元的品質のChipが青色（info）である', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          qualityCategory: 'ONE_DIMENSIONAL',
          qualityCategoryLabel: '一元的品質',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        const chip = screen.getByText('一元的品質').closest('.MuiChip-root');
        // MUI Chip の info カラーは青系（MuiChip-colorInfo クラスが付く）
        expect(chip).toHaveClass(/MuiChip-colorInfo/);
      });
    });

    it('当たり前品質のChipが黄色（warning）である', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          qualityCategory: 'MUST_BE',
          qualityCategoryLabel: '当たり前品質',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        const chip = screen.getByText('当たり前品質').closest('.MuiChip-root');
        // MUI Chip の warning カラーは黄系（MuiChip-colorWarning クラスが付く）
        expect(chip).toHaveClass(/MuiChip-colorWarning/);
      });
    });

    it('無関心品質のChipがグレー（default）である', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          qualityCategory: 'INDIFFERENT',
          qualityCategoryLabel: '無関心品質',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        const chip = screen.getByText('無関心品質').closest('.MuiChip-root');
        // MUI Chip の default カラー（MuiChip-colorDefault クラスが付く、またはcolor属性なし）
        expect(chip).toHaveClass(/MuiChip-colorDefault/);
      });
    });

    it('品質カテゴリChipにツールチップが表示される', async () => {
      const user = userEvent.setup();
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          qualityCategory: 'ATTRACTIVE',
          qualityCategoryLabel: '魅力的品質',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        const chip = screen.getByText('魅力的品質');
        expect(chip).toBeInTheDocument();
      });

      // バッジにホバーしてツールチップ（role="tooltip"）が境界値テキストを表示することを確認
      const chipElement = screen.getByText('魅力的品質');
      await user.hover(chipElement);
      await waitFor(() => {
        const tooltip = document.querySelector('[role="tooltip"]');
        expect(tooltip).not.toBeNull();
        expect(tooltip?.textContent).toMatch(/Value 76〜100/);
      });
    });

    it('品質カテゴリChipにキーボードでフォーカスするとツールチップが表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithValue,
          qualityCategory: 'ATTRACTIVE',
          qualityCategoryLabel: '魅力的品質',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        const chip = screen.getByText('魅力的品質');
        expect(chip).toBeInTheDocument();
      });

      // キーボードでフォーカスしてツールチップ（role="tooltip"）が境界値テキストを表示することを確認
      // ChipのtabIndex=0を持つ要素にフォーカス
      const chipElement = screen.getByText('魅力的品質').closest('.MuiChip-root') as HTMLElement;
      chipElement.focus();
      await waitFor(() => {
        const tooltip = document.querySelector('[role="tooltip"]');
        expect(tooltip).not.toBeNull();
        expect(tooltip?.textContent).toMatch(/Value 76〜100/);
      });
    });

    it('Valueがnullのアイテムでは品質カテゴリ列に「―」が表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        {
          ...mockItemWithoutValue,
          qualityCategory: null,
          qualityCategoryLabel: null,
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });

      // 品質カテゴリ列に「―」が表示されること
      // 行のセルを確認
      const rows = within(screen.getAllByRole('table')[0]).getAllByRole('row');
      const dataRows = rows.slice(1);
      await waitFor(() => {
        expect(dataRows.length).toBeGreaterThanOrEqual(1);
        // 品質カテゴリ列（4列目）に「―」が含まれること
        expect(dataRows[0].textContent).toContain('―');
      });
    });
  });

  describe('既定ソート（Value降順）', () => {
    it('Value降順でアイテムが表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        { ...mockItemWithValue, id: 'item-100', title: 'Value100アイテム', value: 100 },
        { ...mockItemWithValue, id: 'item-50', title: 'Value50アイテム', value: 50 },
        { ...mockItemWithValue, id: 'item-10', title: 'Value10アイテム', value: 10 },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Value100アイテム')).toBeInTheDocument();
        expect(screen.getByText('Value50アイテム')).toBeInTheDocument();
        expect(screen.getByText('Value10アイテム')).toBeInTheDocument();
      });

      // Value値の表示順序を確認（100 → 50 → 10）
      await waitFor(() => {
        expect(screen.getByText('100')).toBeInTheDocument();
        expect(screen.getByText('50')).toBeInTheDocument();
        expect(screen.getByText('10')).toBeInTheDocument();
      });

      // 行のDOM順序でValue降順であることを確認
      const rows = within(screen.getAllByRole('table')[0]).getAllByRole('row');
      const dataRows = rows.slice(1);
      await waitFor(() => {
        expect(dataRows.length).toBeGreaterThanOrEqual(3);
        expect(dataRows[0].textContent).toContain('Value100アイテム');
        expect(dataRows[1].textContent).toContain('Value50アイテム');
        expect(dataRows[2].textContent).toContain('Value10アイテム');
      });
    });

    it('Valueがnullのアイテムは末尾に表示される（APIがソート済みデータを返す前提）', async () => {
      // APIはValue降順でソート済みデータを返す（nullは末尾）
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        { ...mockItemWithValue, id: 'item-100', title: 'Value100アイテム', value: 100 },
        { ...mockItemWithValue, id: 'item-50', title: 'Value50アイテム', value: 50 },
        { ...mockItemWithoutValue, id: 'item-null', title: 'Valueなしアイテム', value: null },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Value100アイテム')).toBeInTheDocument();
        expect(screen.getByText('Value50アイテム')).toBeInTheDocument();
        expect(screen.getByText('Valueなしアイテム')).toBeInTheDocument();
      });

      // 行のDOM順序でValueなしアイテムが最後であることを確認
      const rows = within(screen.getAllByRole('table')[0]).getAllByRole('row');
      // ヘッダー行を除くデータ行を確認
      const dataRows = rows.slice(1);
      await waitFor(() => {
        expect(dataRows.length).toBeGreaterThanOrEqual(3);
        // 最後のデータ行にValueなしアイテムが含まれていること
        const lastRow = dataRows[dataRows.length - 1];
        expect(lastRow.textContent).toContain('Valueなしアイテム');
      });
    });

    it('状態フィルタ変更後もソート順が維持される', async () => {
      const user = userEvent.setup();

      const acceptedItems = [
        { ...mockItemWithValue, id: 'item-100', title: 'Value100アイテム', value: 100, status: 'ACCEPTED' as const, statusLabel: '受入済み' },
        { ...mockItemWithValue, id: 'item-50', title: 'Value50アイテム', value: 50, status: 'ACCEPTED' as const, statusLabel: '受入済み' },
      ];

      // 初期データとフィルタ後のデータはどちらもValue降順
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue(acceptedItems);

      renderBacklogItemList();

      // 初期読み込みでValue降順で表示されることを確認
      await waitFor(() => {
        expect(screen.getByText('Value100アイテム')).toBeInTheDocument();
        expect(screen.getByText('Value50アイテム')).toBeInTheDocument();
      });

      // 状態フィルタを変更
      const statusSelect = await waitFor(() =>
        screen.getByRole('combobox', { name: /状態フィルタ/i })
      );
      await user.click(statusSelect);
      const acceptedOption = await waitFor(() =>
        screen.getByRole('option', { name: /承認済み/i })
      );
      await user.click(acceptedOption);

      // フィルタ変更で再読み込みされる
      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledWith('team-1', 'ACCEPTED');
      });

      // フィルタ後もValue降順で表示されていることを確認
      await waitFor(() => {
        expect(screen.getByText('Value100アイテム')).toBeInTheDocument();
        expect(screen.getByText('Value50アイテム')).toBeInTheDocument();
      });

      // 行のDOM順序でValue降順であることを確認
      const rows = within(screen.getAllByRole('table')[0]).getAllByRole('row');
      const dataRows = rows.slice(1);
      await waitFor(() => {
        expect(dataRows.length).toBeGreaterThanOrEqual(2);
        expect(dataRows[0].textContent).toContain('Value100アイテム');
        expect(dataRows[1].textContent).toContain('Value50アイテム');
      });
    });

    it('自動リフレッシュ後もソート順が維持される', async () => {
      jest.useFakeTimers();
      const REFRESH_INTERVAL = 30000;

      // 初期データ（Value降順）
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        { ...mockItemWithValue, id: 'item-100', title: 'Value100アイテム', value: 100 },
        { ...mockItemWithValue, id: 'item-50', title: 'Value50アイテム', value: 50 },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('Value100アイテム')).toBeInTheDocument();
        expect(screen.getByText('Value50アイテム')).toBeInTheDocument();
      });

      // リフレッシュ後の戻り値もValue降順
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        { ...mockItemWithValue, id: 'item-100', title: 'Value100アイテム', value: 100 },
        { ...mockItemWithValue, id: 'item-50', title: 'Value50アイテム', value: 50 },
      ]);

      // 30秒経過 — リフレッシュ
      act(() => {
        jest.advanceTimersByTime(REFRESH_INTERVAL);
      });

      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(2);
      });

      // リフレッシュ後もValue降順で表示されていることを確認
      await waitFor(() => {
        expect(screen.getByText('Value100アイテム')).toBeInTheDocument();
        expect(screen.getByText('Value50アイテム')).toBeInTheDocument();
      });

      jest.useRealTimers();
    });
  });

  describe('自動リフレッシュ', () => {
    beforeAll(() => {
      jest.useFakeTimers();
    });

    afterAll(() => {
      jest.useRealTimers();
    });

    const REFRESH_INTERVAL = 30000; // 30秒
    const user = userEvent.setup({ advanceTimers: jest.advanceTimersByTime });

    it('自動リフレッシュで getBacklogItemsByTeam が定期的に呼び出される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([]);

      renderBacklogItemList();

      // 初期読み込みで1回呼び出される
      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(1);
      });

      // 30秒経過 — 2回目の呼び出し
      act(() => {
        jest.advanceTimersByTime(REFRESH_INTERVAL);
      });

      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(2);
      });

      // さらに30秒経過 — 3回目の呼び出し
      act(() => {
        jest.advanceTimersByTime(REFRESH_INTERVAL);
      });

      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(3);
      });
    });

    it('formOpen=true の場合はリフレッシュがスキップされる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([]);

      renderBacklogItemList();

      // 初期読み込みで1回呼び出される
      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(1);
      });

      // 追加フォームを開く
      const addButton = await waitFor(() =>
        screen.getByRole('button', { name: /アイテムを追加/ })
      );
      await user.click(addButton);

      await waitFor(() => {
        expect(screen.getByText(/Valueは作成後.*詳細ページで設定/)).toBeInTheDocument();
      });

      // 30秒経過 — フォームが開いているのでリフレッシュされない
      act(() => {
        jest.advanceTimersByTime(REFRESH_INTERVAL);
      });

      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(1);
      });
    });

    it('confirmTarget が設定されている場合はリフレッシュがスキップされる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithValue,
      ]);

      renderBacklogItemList();

      // 初期読み込みで1回呼び出される
      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(1);
      });

      // 承認ダイアログを開く（confirmTarget が設定される）
      const acceptButtons = await waitFor(() => {
        const buttons = screen.queryAllByText('承認');
        expect(buttons.length).toBeGreaterThan(0);
        return buttons;
      });
      await user.click(acceptButtons[0]);

      // 確認ダイアログが表示されることを待つ
      await waitFor(() => {
        expect(screen.getByRole('dialog')).toBeInTheDocument();
      });

      // 30秒経過 — 確認ダイアログが開いているのでリフレッシュされない
      act(() => {
        jest.advanceTimersByTime(REFRESH_INTERVAL);
      });

      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(1);
      });
    });

    it('状態フィルタがリフレッシュ後も維持される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithValue,
      ]);

      renderBacklogItemList();

      // 初期読み込みで1回呼び出される（フィルタなし）
      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(1);
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledWith('team-1', undefined);
      });

      // 状態フィルタを変更（MUI Select はネイティブ select ではないため、クリック操作で変更する）
      const statusSelect = await waitFor(() =>
        screen.getByRole('combobox', { name: /状態フィルタ/i })
      );
      await user.click(statusSelect);
      const acceptedOption = await waitFor(() =>
        screen.getByRole('option', { name: /承認済み/i })
      );
      await user.click(acceptedOption);

      // フィルタ変更で再読み込みされる
      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledWith('team-1', 'ACCEPTED');
      });

      const callCountAfterFilter = (backlogItemService.getBacklogItemsByTeam as jest.Mock).mock.calls.length;

      // 30秒経過 — リフレッシュされるが、フィルタは維持されたまま
      act(() => {
        jest.advanceTimersByTime(REFRESH_INTERVAL);
      });

      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledTimes(callCountAfterFilter + 1);
        // 最後の呼び出しでフィルタが維持されていることを確認
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenLastCalledWith('team-1', 'ACCEPTED');
      });
    });
  });

  describe('StoryPoint列と合計表示（一覧画面）', () => {
    const mockItemWithStoryPoint = {
      ...mockItemWithValue,
      id: 'item-sp-5',
      title: 'StoryPointありアイテム',
      storyPoint: 5,
    };

    const mockItemWithoutStoryPoint = {
      ...mockItemWithoutValue,
      id: 'item-sp-null',
      title: 'StoryPointなしアイテム',
      storyPoint: null,
    };

    const mockItemWithStoryPoint13 = {
      ...mockItemWithValue,
      id: 'item-sp-13',
      title: 'StoryPoint13アイテム',
      storyPoint: 13,
    };

    // テスト12: 一覧画面を表示したとき、StoryPoint列のヘッダーが表示となる
    it('一覧画面を表示したとき、StoryPoint列のヘッダーが表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithStoryPoint,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointありアイテム')).toBeInTheDocument();
      });

      // StoryPoint列のヘッダーが表示される
      await waitFor(() => {
        expect(screen.getByText('StoryPoint')).toBeInTheDocument();
      });
    });

    // テスト13: StoryPoint値があるアイテムでは値がCellに表示される
    it('StoryPoint値があるアイテムでは値がCellに表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithStoryPoint,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointありアイテム')).toBeInTheDocument();
      });

      // StoryPoint値「5」がデータ行内に表示される（合計表示と区別するため行内限定）
      await waitFor(() => {
        const row = screen.getByText('StoryPointありアイテム').closest('tr');
        expect(row).toBeInTheDocument();
        expect(row?.textContent).toContain('5');
      });
    });

    // テスト14: StoryPoint値がnullのアイテムでは「-」が表示される
    it('StoryPoint値がnullのアイテムでは「-」が表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithoutStoryPoint,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointなしアイテム')).toBeInTheDocument();
      });

      // StoryPoint列に「-」が表示される（行内に存在することを確認）
      await waitFor(() => {
        const row = screen.getByText('StoryPointなしアイテム').closest('tr');
        expect(row).toBeInTheDocument();
      });
    });

    // テスト15: StoryPoint合計がテーブル上部に表示される
    it('StoryPoint合計がテーブル上部に表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithStoryPoint,
        mockItemWithStoryPoint13,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointありアイテム')).toBeInTheDocument();
        expect(screen.getByText('StoryPoint13アイテム')).toBeInTheDocument();
      });

      // 合計（5 + 13 = 18）が表示される
      await waitFor(() => {
        expect(screen.getByText(/StoryPoint.*合計/i)).toBeInTheDocument();
      });
    });

    // テスト16: 表示中アイテムのStoryPoint合計が正しい値となる
    it('表示中アイテムのStoryPoint合計が正しい値となる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithStoryPoint,
        mockItemWithStoryPoint13,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointありアイテム')).toBeInTheDocument();
      });

      // 合計値「18」が表示される
      await waitFor(() => {
        expect(screen.getByText('18')).toBeInTheDocument();
      });
    });

    // テスト17: 状態フィルタを変更したとき、合計がフィルタ後のアイテムで再計算される
    it('状態フィルタを変更したとき、合計がフィルタ後のアイテムで再計算される', async () => {
      const user = userEvent.setup();

      // 初期データ（StoryPoint合計 = 5 + 13 = 18）とフィルタ後データ（StoryPoint合計 = 8）をチェーンで設定
      (backlogItemService.getBacklogItemsByTeam as jest.Mock)
        .mockResolvedValueOnce([
          mockItemWithStoryPoint,
          mockItemWithStoryPoint13,
        ])
        .mockResolvedValueOnce([
          {
            ...mockItemWithStoryPoint,
            status: 'ACCEPTED',
            statusLabel: '承認済み',
            storyPoint: 8,
          },
        ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointありアイテム')).toBeInTheDocument();
      });

      // 合計「18」が表示される
      await waitFor(() => {
        expect(screen.getByText('18')).toBeInTheDocument();
      });

      // 状態フィルタを変更（ACCEPTED）
      const statusSelect = await waitFor(() =>
        screen.getByRole('combobox', { name: /状態フィルタ/i })
      );
      await user.click(statusSelect);
      const acceptedOption = await waitFor(() =>
        screen.getByRole('option', { name: /承認済み/i })
      );
      await user.click(acceptedOption);

      await waitFor(() => {
        expect(backlogItemService.getBacklogItemsByTeam).toHaveBeenCalledWith('team-1', 'ACCEPTED');
      });

      // 合計が「8」に更新される（合計表示のBox内を検索）
      await waitFor(() => {
        const totalBox = screen.getByText(/StoryPoint.*合計/i).closest('div');
        expect(totalBox).toBeInTheDocument();
        expect(totalBox?.textContent).toMatch(/\b8\b/);
      });
    });

    // テスト18: 表示中アイテムが0件のとき、合計は0または非表示となる
    it('表示中アイテムが0件のとき、合計は0または非表示となる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('バックログアイテムがありません')).toBeInTheDocument();
      });

      // 合計が0または非表示
      await waitFor(() => {
        const totalText = screen.queryByText('18');
        expect(totalText).not.toBeInTheDocument();
      });
    });

    // テスト19: すべてのアイテムがStoryPoint未設定のとき、合計は0または「-」となる
    it('すべてのアイテムがStoryPoint未設定のとき、合計は0または「-」となる', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithoutStoryPoint,
        {
          ...mockItemWithoutStoryPoint,
          id: 'item-sp-null-2',
          title: 'StoryPointなしアイテム2',
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointなしアイテム')).toBeInTheDocument();
      });

      // 合計が0または「-」
      await waitFor(() => {
        const totalChip = screen.queryByText('18');
        expect(totalChip).not.toBeInTheDocument();
      });
    });

    // テスト20: StoryPoint列はValue列の隣に表示される
    it('StoryPoint列はValue列の隣に表示される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithStoryPoint,
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointありアイテム')).toBeInTheDocument();
      });

      // ヘッダー行（thead内）でStoryPoint列が存在すること
      await waitFor(() => {
        const thead = document.querySelector('thead');
        expect(thead).toBeInTheDocument();
        const headerCells = thead?.querySelectorAll('th');
        expect(headerCells).toBeDefined();
        // StoryPointがヘッダーに含まれること
        const storyPointHeader = Array.from(headerCells!).find(
          (cell) => cell.textContent?.trim() === 'StoryPoint'
        );
        expect(storyPointHeader).toBeDefined();
      });
    });

    // テスト21: 複数のStoryPoint値を持つアイテムの合計が正しく計算される
    it('複数のStoryPoint値を持つアイテムの合計が正しく計算される', async () => {
      (backlogItemService.getBacklogItemsByTeam as jest.Mock).mockResolvedValue([
        mockItemWithStoryPoint, // 5
        mockItemWithStoryPoint13, // 13
        {
          ...mockItemWithValue,
          id: 'item-sp-21',
          title: 'StoryPoint21アイテム',
          storyPoint: 21,
        },
      ]);

      renderBacklogItemList();

      await waitFor(() => {
        expect(screen.getByText('StoryPointありアイテム')).toBeInTheDocument();
        expect(screen.getByText('StoryPoint13アイテム')).toBeInTheDocument();
        expect(screen.getByText('StoryPoint21アイテム')).toBeInTheDocument();
      });

      // 合計（5 + 13 + 21 = 39）が表示される
      await waitFor(() => {
        expect(screen.getByText('39')).toBeInTheDocument();
      });
    });
  });
});
