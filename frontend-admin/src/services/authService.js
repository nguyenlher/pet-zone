import axios from 'axios';
import api from './api';

export const authService = {
  login: async (email, password, captchaToken) => {
    const response = await axios.post(
      '/api/auth/login',
      { email, password, captchaToken },
      { withCredentials: true }
    );
    return response.data;
  },

  logout: async () => {
    await axios.post('/api/auth/logout', null, { withCredentials: true });
  },

  getMe: async () => {
    const response = await axios.get('/api/auth/me', { withCredentials: true });
    return response.data;
  },

  getProfile: async () => {
    const response = await api.get('/api/me/profile');
    return response.data;
  },
};
