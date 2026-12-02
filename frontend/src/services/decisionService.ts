import api from './api';

export interface Decision {
  id: string;
  scrumTeamId: string;
  content: string;
  rationale: string;
  deciderEmployeeId: string;
  impactScope?: string;
  recorderEmployeeId: string;
  createdAt: string;
  updatedAt?: string;
}

export interface RecordDecisionRequest {
  scrumTeamId: string;
  content: string;
  rationale: string;
  deciderEmployeeId: string;
  impactScope?: string;
  actorEmployeeId: string;
}

const decisionService = {
  async getDecisions(scrumTeamId: string): Promise<Decision[]> {
    const response = await api.get('/v1/decisions', {
      params: {scrumTeamId},
    });
    return response.data;
  },

  async getDecision(decisionId: string): Promise<Decision> {
    const response = await api.get(`/v1/decisions/${decisionId}`);
    return response.data;
  },

  async recordDecision(request: RecordDecisionRequest): Promise<Decision> {
    const response = await api.post('/v1/decisions', request);
    return response.data;
  },
};

export default decisionService;
