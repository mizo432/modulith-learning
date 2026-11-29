import api from './api';

export type UndecidedItemCategory =
  | 'FUNCTION'
  | 'DESIGN'
  | 'IMPLEMENTATION'
  | 'TEST'
  | 'OTHER';

export type UndecidedItemStatus = 'UNDECIDED' | 'DECIDED' | 'REJECTED';

export interface UndecidedItem {
  id: string;
  scrumTeamId: string;
  title: string;
  category: UndecidedItemCategory;
  categoryLabel: string;
  details?: string;
  status: UndecidedItemStatus;
  statusLabel: string;
  decisionContent?: string;
  rejectionReason?: string;
  creatorEmployeeId: string;
  createdAt: string;
  updatedAt?: string;
}

export interface CreateUndecidedItemRequest {
  scrumTeamId: string;
  title: string;
  category: UndecidedItemCategory;
  details?: string;
  actorEmployeeId: string;
}

export interface UpdateUndecidedItemStatusRequest {
  status: 'DECIDED' | 'REJECTED';
  decisionContent?: string;
  rejectionReason?: string;
  actorEmployeeId: string;
}

const undecidedItemService = {
  async getUndecidedItems(scrumTeamId: string): Promise<UndecidedItem[]> {
    const response = await api.get('/v1/undecided-items', {
      params: {scrumTeamId},
    });
    return response.data;
  },

  async getUndecidedItem(undecidedItemId: string): Promise<UndecidedItem> {
    const response = await api.get(`/v1/undecided-items/${undecidedItemId}`);
    return response.data;
  },

  async createUndecidedItem(
    request: CreateUndecidedItemRequest,
  ): Promise<UndecidedItem> {
    const response = await api.post('/v1/undecided-items', request);
    return response.data;
  },

  async updateUndecidedItemStatus(
    undecidedItemId: string,
    request: UpdateUndecidedItemStatusRequest,
  ): Promise<UndecidedItem> {
    const response = await api.patch(
      `/v1/undecided-items/${undecidedItemId}/status`,
      request,
    );
    return response.data;
  },
};

export default undecidedItemService;
