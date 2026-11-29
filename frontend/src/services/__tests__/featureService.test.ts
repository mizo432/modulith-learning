// Mock the api module before importing featureService
const mockGet = jest.fn();
const mockPost = jest.fn();
const mockPut = jest.fn();
const mockDelete = jest.fn();
jest.mock('../api', () => ({
  __esModule: true,
  default: {
    get: (...args: any[]) => mockGet(...args),
    post: (...args: any[]) => mockPost(...args),
    put: (...args: any[]) => mockPut(...args),
    delete: (...args: any[]) => mockDelete(...args),
  },
}));

import featureService, { Feature } from '../featureService';

const mockFeature: Feature = {
  id: '100',
  name: 'テストフィーチャー',
  description: '説明',
  status: 'PLANNED',
  statusLabel: '計画中',
  scrumTeamId: 'team-1',
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T01:00:00Z',
};

describe('featureService', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  it('getFeatures は GET /v1/features に scrumTeamId を渡す', async () => {
    mockGet.mockResolvedValue({ data: [mockFeature] });

    const result = await featureService.getFeatures('team-1');

    expect(mockGet).toHaveBeenCalledWith('/v1/features', {
      params: { scrumTeamId: 'team-1' },
    });
    expect(result).toEqual([mockFeature]);
  });

  it('getFeature は GET /v1/features/{id} を呼ぶ', async () => {
    mockGet.mockResolvedValue({ data: mockFeature });

    const result = await featureService.getFeature('100');

    expect(mockGet).toHaveBeenCalledWith('/v1/features/100');
    expect(result).toEqual(mockFeature);
  });

  it('createFeature は POST /v1/features にリクエストボディを渡す', async () => {
    mockPost.mockResolvedValue({ data: mockFeature });

    const result = await featureService.createFeature({
      name: 'テストフィーチャー',
      description: '説明',
      scrumTeamId: 'team-1',
      actorEmployeeId: 'emp-1',
    });

    expect(mockPost).toHaveBeenCalledWith('/v1/features', {
      name: 'テストフィーチャー',
      description: '説明',
      scrumTeamId: 'team-1',
      actorEmployeeId: 'emp-1',
    });
    expect(result).toEqual(mockFeature);
  });

  it('updateFeature は PUT /v1/features/{id} にリクエストボディを渡す', async () => {
    mockPut.mockResolvedValue({ data: mockFeature });

    const result = await featureService.updateFeature('100', {
      name: '更新名',
      status: 'IN_PROGRESS',
      scrumTeamId: 'team-1',
      actorEmployeeId: 'emp-1',
    });

    expect(mockPut).toHaveBeenCalledWith('/v1/features/100', {
      name: '更新名',
      status: 'IN_PROGRESS',
      scrumTeamId: 'team-1',
      actorEmployeeId: 'emp-1',
    });
    expect(result).toEqual(mockFeature);
  });

  it('deleteFeature は DELETE /v1/features/{id} にボディを渡す', async () => {
    mockDelete.mockResolvedValue({});

    await featureService.deleteFeature('100', 'team-1', 'emp-1');

    expect(mockDelete).toHaveBeenCalledWith('/v1/features/100', {
      data: { scrumTeamId: 'team-1', actorEmployeeId: 'emp-1' },
    });
  });

  it('assignBacklogItem は POST /v1/features/{id}/backlog-items/{itemId} にボディを渡す', async () => {
    mockPost.mockResolvedValue({});

    await featureService.assignBacklogItem('100', '200', 'team-1', 'emp-1');

    expect(mockPost).toHaveBeenCalledWith('/v1/features/100/backlog-items/200', {
      scrumTeamId: 'team-1',
      actorEmployeeId: 'emp-1',
    });
  });

  it('removeBacklogItem は DELETE /v1/features/{id}/backlog-items/{itemId} にボディを渡す', async () => {
    mockDelete.mockResolvedValue({});

    await featureService.removeBacklogItem('100', '200', 'team-1', 'emp-1');

    expect(mockDelete).toHaveBeenCalledWith('/v1/features/100/backlog-items/200', {
      data: { scrumTeamId: 'team-1', actorEmployeeId: 'emp-1' },
    });
  });
});
