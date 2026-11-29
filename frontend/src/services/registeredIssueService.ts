import api from './api';

export interface RegisteredIssue {
  id: string;
  scrumTeamId: string;
  title: string;
  details: string;
  impact?: string;
  background?: string;
  registrantEmployeeId: string;
  createdAt: string;
  updatedAt?: string;
}

export interface CreateRegisteredIssueRequest {
  scrumTeamId: string;
  title: string;
  details: string;
  impact?: string;
  background?: string;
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

  async createRegisteredIssue(
    request: CreateRegisteredIssueRequest,
  ): Promise<RegisteredIssue> {
    const response = await api.post('/v1/registered-issues', request);
    return response.data;
  },
};

export default registeredIssueService;
