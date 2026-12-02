import api from './api';

// Persona type definition (INF-DIS-07)
export interface Persona {
  id: number;
  name: string;
  userProfile: string;
  needs?: string;
  usageContext?: string;
  assumptions?: string;
  rationale?: string;
  createdAt: string;
  updatedAt: string;
}

// Persona create request type
export interface PersonaCreateRequest {
  name: string;
  userProfile: string;
  needs?: string;
  usageContext?: string;
  assumptions?: string;
  rationale?: string;
}

// Persona service functions
const personaService = {
  // Get all personas
  getPersonas: async (): Promise<Persona[]> => {
    const response = await api.get('/v1/personas');
    return response.data;
  },

  // Get persona by ID
  getPersona: async (id: number): Promise<Persona> => {
    const response = await api.get(`/v1/personas/${id}`);
    return response.data;
  },

  // Create a new persona
  createPersona: async (persona: PersonaCreateRequest): Promise<Persona> => {
    const response = await api.post('/v1/personas', persona);
    return response.data;
  }
};

export default personaService;
