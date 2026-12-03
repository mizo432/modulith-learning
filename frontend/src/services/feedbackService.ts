import api from './api';

export type FeedbackStatus = 'NEW' | 'CLASSIFIED' | 'HANDLED';

export type FeedbackCategory =
  | 'FEATURE_REQUEST'
  | 'BUG_REPORT'
  | 'IMPROVEMENT'
  | 'QUESTION'
  | 'OTHER';

export interface Feedback {
  id: string;
  scrumTeamId: string;
  content: string;
  rating?: number | null;
  problemId?: string | null;
  category?: FeedbackCategory | null;
  status: FeedbackStatus;
  handlingReason?: string | null;
  submitterEmployeeId: string;
  createdAt: string;
  updatedAt?: string;
}

export interface CreateFeedbackRequest {
  scrumTeamId: string;
  content: string;
  rating?: number;
  problemId?: string;
  category?: FeedbackCategory;
  actorEmployeeId: string;
}

export interface UpdateFeedbackRequest {
  actorEmployeeId: string;
  status: FeedbackStatus;
  handlingReason?: string;
  category?: FeedbackCategory | null;
}

const feedbackService = {
  async getFeedbacks(scrumTeamId: string): Promise<Feedback[]> {
    const response = await api.get('/v1/feedbacks', {
      params: {scrumTeamId},
    });
    return response.data;
  },

  async getFeedback(feedbackId: string): Promise<Feedback> {
    const response = await api.get(`/v1/feedbacks/${feedbackId}`);
    return response.data;
  },

  async createFeedback(request: CreateFeedbackRequest): Promise<Feedback> {
    const response = await api.post('/v1/feedbacks', request);
    return response.data;
  },

  async updateFeedback(
    feedbackId: string,
    request: UpdateFeedbackRequest,
  ): Promise<Feedback> {
    const response = await api.patch(`/v1/feedbacks/${feedbackId}`, request);
    return response.data;
  },
};

export default feedbackService;
