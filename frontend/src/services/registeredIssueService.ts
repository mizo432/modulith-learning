import api from './api';

export type RegisteredIssueStatus =
  | 'OPEN'
  | 'IN_PROGRESS'
  | 'RESOLVED'
  | 'REJECTED';

export type RegisteredIssueUrgency = 'HIGH' | 'MEDIUM' | 'LOW';

export interface RegisteredIssue {
  id: string;
  scrumTeamId: string;
  title: string;
  details: string;
  impact?: string;
  background?: string;
  status: RegisteredIssueStatus;
  urgency?: RegisteredIssueUrgency | null;
  registrantEmployeeId: string;
  createdAt: string;
  updatedAt?: string;
}

export interface UpdateRegisteredIssueRequest {
  title: string;
  details: string;
  impact?: string;
  background?: string;
  status: RegisteredIssueStatus;
  urgency?: RegisteredIssueUrgency | null;
  actorEmployeeId: string;
}

export interface CreateRegisteredIssueRequest {
  scrumTeamId: string;
  title: string;
  details: string;
  impact?: string;
  background?: string;
  urgency?: RegisteredIssueUrgency;
  actorEmployeeId: string;
}

const registeredIssueService = {
  async getRegisteredIssues(scrumTeamId: string): Promise<RegisteredIssue[]> {
    const response = await api.get('/v1/registered-issues', {
      params: {scrumTeamId},
    });
    return response.data;
  },

  async getRegisteredIssue(registeredIssueId: string): Promise<RegisteredIssue> {
    const response = await api.get(`/v1/registered-issues/${registeredIssueId}`);
    return response.data;
  },

  async updateRegisteredIssue(
    registeredIssueId: string,
    request: UpdateRegisteredIssueRequest,
  ): Promise<RegisteredIssue> {
    const response = await api.put(
      `/v1/registered-issues/${registeredIssueId}`,
      request,
    );
    return response.data;
  },

  async createRegisteredIssue(
    request: CreateRegisteredIssueRequest,
  ): Promise<RegisteredIssue> {
    const response = await api.post('/v1/registered-issues', request);
    return response.data;
  },
};

export default registeredIssueService;
