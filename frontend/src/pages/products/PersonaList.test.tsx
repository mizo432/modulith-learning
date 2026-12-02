import React from 'react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import PersonaList from './PersonaList';
import personaService, {Persona} from '../../services/personaService';

jest.mock('../../services/personaService');

const mockService = personaService as jest.Mocked<typeof personaService>;

const persona: Persona = {
  id: 1,
  name: '開発リーダー像',
  userProfile: '開発チームのリーダー',
  needs: '要求の全体像を把握したい',
  createdAt: '2026-12-02T10:00:00',
  updatedAt: '2026-12-02T10:00:00'
};

beforeEach(() => {
  jest.clearAllMocks();
});

test('ペルソナ一覧が表示される', async () => {
  mockService.getPersonas.mockResolvedValue([persona]);

  render(<PersonaList/>);

  expect(await screen.findByText('開発リーダー像')).toBeInTheDocument();
  expect(screen.getByText('開発チームのリーダー')).toBeInTheDocument();
  expect(screen.getByText('要求の全体像を把握したい')).toBeInTheDocument();
});

test('ペルソナが未登録のとき、未登録メッセージが表示される', async () => {
  mockService.getPersonas.mockResolvedValue([]);

  render(<PersonaList/>);

  expect(await screen.findByText('ペルソナが登録されていません。')).toBeInTheDocument();
});

test('作成ダイアログで入力して保存したとき、createPersonaが呼ばれ成功メッセージが表示される', async () => {
  const user = userEvent.setup();
  mockService.getPersonas.mockResolvedValueOnce([]).mockResolvedValue([persona]);
  mockService.createPersona.mockResolvedValue(persona);

  render(<PersonaList/>);
  await screen.findByText('ペルソナが登録されていません。');

  await user.click(screen.getByRole('button', {name: 'ペルソナを作成'}));
  await user.type(screen.getByLabelText(/ペルソナ名/), '開発リーダー像');
  await user.type(screen.getByLabelText(/ユーザー像/), '開発チームのリーダー');
  await user.click(screen.getByRole('button', {name: '保存'}));

  await waitFor(() => {
    expect(mockService.createPersona).toHaveBeenCalledWith({
      name: '開発リーダー像',
      userProfile: '開発チームのリーダー',
      needs: undefined,
      usageContext: undefined,
      assumptions: undefined,
      rationale: undefined
    });
  });
  expect(await screen.findByText('ペルソナを作成しました。')).toBeInTheDocument();
});

test('名前が未入力のとき、保存ボタンが無効になる', async () => {
  const user = userEvent.setup();
  mockService.getPersonas.mockResolvedValue([]);

  render(<PersonaList/>);
  await screen.findByText('ペルソナが登録されていません。');

  await user.click(screen.getByRole('button', {name: 'ペルソナを作成'}));
  await user.type(screen.getByLabelText(/ユーザー像/), '開発チームのリーダー');

  expect(screen.getByRole('button', {name: '保存'})).toBeDisabled();
});

test('一覧の取得に失敗したとき、エラーメッセージが表示される', async () => {
  mockService.getPersonas.mockRejectedValue(new Error('network error'));

  render(<PersonaList/>);

  expect(await screen.findByText('ペルソナの取得に失敗しました。')).toBeInTheDocument();
});
