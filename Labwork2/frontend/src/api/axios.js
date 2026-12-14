import axios from 'axios';

export const API_BASE_URL = '/api';

const api = axios.create({ baseURL: API_BASE_URL });
let csrf = null;

api.interceptors.request.use(config => {
    if (csrf && !['get', 'head', 'options'].includes(config.method)) {
        config.headers.set(csrf.csrfHeader, csrf.csrfToken);
    }
    return config;
});

api.interceptors.response.use(undefined, error => {
    if (error.response?.status === 401 && error.config?.url !== '/login') {
        window.dispatchEvent(new Event('session-expired'));
    }
    return Promise.reject(error);
});

export async function fetchSession() {
    const { data } = await api.get('/session');
    csrf = data;
    return data;
}

export function apiErrorMessage(error) {
    const data = error.response?.data;
    if (typeof data?.detail === 'string') return data.detail;
    if (typeof data?.error === 'string') return data.error;
    if (data && typeof data === 'object') {
        const fields = Object.entries(data)
            .filter(([, message]) => typeof message === 'string')
            .map(([field, message]) => field + ': ' + message);
        if (fields.length) return fields.join(' | ');
    }
    return error.message || 'Ошибка сервера';
}

export default api;
