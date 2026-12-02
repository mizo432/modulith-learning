import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import SourceControlLinkSection from './SourceControlLinkSection';
import sourceControlLinkService from '../../services/sourceControlLinkService';

jest.mock('../../services/sourceControlLinkService', () => ({
  __esModule: true,
  default: {
    getLinks: jest.fn(),
    addLink: jest.fn(),
    removeLink: jest.fn(),
  },
}));

const emptyLinks = {backlogItemId: 'item-100', links: []};

const filledLinks = {
  backlogItemId: 'item-100',
  links: [
    {
      linkId: 'link-1',
      linkType: 'COMMIT',
      linkTypeLabel: 'コミット',
      identifier: 'abc1234',
      url: 'https://example.com/commit/abc1234',
      title: 'feat: ソース管理情報を関連付ける',
      linkedBy: 'emp-1',
      createdAt: '2026-12-02T10:00:00',
    },
    {
      linkId: 'link-2',
      linkType: 'PULL_REQUEST',
      linkTypeLabel: 'プルリクエスト',
      identifier: '123',
      url: null,
      title: null,
      linkedBy: 'emp-1',
      createdAt: '2026-12-02T11:00:00',
    },
  ],
};

function renderSection(canEdit = true) {
  const props = {
    backlogItemId: 'item-100',
    actorEmployeeId: 'emp-1',
    canEdit,
    onSuccess: jest.fn(),
    onError: jest.fn(),
  };
  render(<SourceControlLinkSection {...props} />);
  return props;
}

describe('SourceControlLinkSection（UC-BL-025）', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  test('セクションを表示したとき、リンクの一覧（種別ラベル・識別子・タイトル）が表示される', async () => {
    (sourceControlLinkService.getLinks as jest.Mock).mockResolvedValue(filledLinks);
    renderSection();
    const commitLink = await screen.findByRole('link', {name: 'abc1234'});
    expect(commitLink).toHaveAttribute('href', 'https://example.com/commit/abc1234');
    expect(screen.getByText('プルリクエスト')).toBeInTheDocument();
    expect(screen.getAllByText('コミット').length).toBeGreaterThan(0);
    expect(screen.getByText('feat: ソース管理情報を関連付ける')).toBeInTheDocument();
    expect(screen.getByText('123')).toBeInTheDocument();
  });

  test('リンクが無いとき、「関連付けられたソース管理情報はありません」と表示される', async () => {
    (sourceControlLinkService.getLinks as jest.Mock).mockResolvedValue(emptyLinks);
    renderSection();
    expect(await screen.findByText('関連付けられたソース管理情報はありません。')).toBeInTheDocument();
  });

  test('種別と識別子とURLとタイトルを入力して保存したとき、リンクが追加され成功が通知される', async () => {
    (sourceControlLinkService.getLinks as jest.Mock).mockResolvedValue(emptyLinks);
    (sourceControlLinkService.addLink as jest.Mock).mockResolvedValue({
      backlogItemId: 'item-100',
      links: [
        {
          linkId: 'link-9',
          linkType: 'BRANCH',
          linkTypeLabel: 'ブランチ',
          identifier: 'feature/828',
          url: 'https://example.com/tree/feature/828',
          title: '作業ブランチ',
          linkedBy: 'emp-1',
          createdAt: '2026-12-02T12:00:00',
        },
      ],
    });
    const props = renderSection();
    const user = userEvent.setup();
    const typeSelect = await screen.findByRole('combobox', {name: /種別/});
    await user.click(typeSelect);
    await user.click(await screen.findByRole('option', {name: 'ブランチ'}));
    await user.type(screen.getByLabelText('識別子'), 'feature/828');
    await user.type(screen.getByLabelText('URL'), 'https://example.com/tree/feature/828');
    await user.type(screen.getByLabelText('タイトル'), '作業ブランチ');
    await user.click(screen.getByRole('button', {name: '関連付ける'}));
    await waitFor(() =>
      expect(sourceControlLinkService.addLink).toHaveBeenCalledWith(
        'item-100',
        'BRANCH',
        'feature/828',
        'https://example.com/tree/feature/828',
        '作業ブランチ',
        'emp-1',
      ),
    );
    expect(await screen.findByText('作業ブランチ')).toBeInTheDocument();
    expect(props.onSuccess).toHaveBeenCalledWith('ソース管理情報を関連付けました。');
  });

  test('解除ボタンを押したとき、そのリンクが一覧から消える', async () => {
    (sourceControlLinkService.getLinks as jest.Mock).mockResolvedValue(filledLinks);
    (sourceControlLinkService.removeLink as jest.Mock).mockResolvedValue({
      backlogItemId: 'item-100',
      links: [filledLinks.links[1]],
    });
    const props = renderSection();
    const removeButton = await screen.findByTestId('remove-source-control-link-link-1');
    await userEvent.setup().click(removeButton);
    await waitFor(() =>
      expect(sourceControlLinkService.removeLink).toHaveBeenCalledWith('item-100', 'link-1', 'emp-1'),
    );
    await waitFor(() => expect(screen.queryByText('abc1234')).not.toBeInTheDocument());
    expect(props.onSuccess).toHaveBeenCalledWith('ソース管理情報の関連付けを解除しました。');
  });

  test('編集できないユーザーには追加フォームと解除ボタンが表示されない', async () => {
    (sourceControlLinkService.getLinks as jest.Mock).mockResolvedValue(filledLinks);
    renderSection(false);
    expect(await screen.findByText('コミット')).toBeInTheDocument();
    expect(screen.queryByRole('button', {name: '関連付ける'})).not.toBeInTheDocument();
    expect(screen.queryByTestId('remove-source-control-link-link-1')).not.toBeInTheDocument();
  });

  test('読み込みに失敗したとき、クラッシュせず空の表示になる', async () => {
    (sourceControlLinkService.getLinks as jest.Mock).mockRejectedValue(new Error('network'));
    renderSection();
    expect(await screen.findByText('関連付けられたソース管理情報はありません。')).toBeInTheDocument();
  });
});
